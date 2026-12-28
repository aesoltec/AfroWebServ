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

/** Scanner d'adresses IP : ping, ports, noms, fabricant, export. */
public class Scanner extends Activity {
    private static final int[] PORTS = {22, 23, 53, 80, 139, 443, 445, 554, 8080, 8291, 8728, 631, 5000, 5555, 7000, 9100, 62078};
    private static final class Host {
        long key; String ip, name = "", mac = "", vendor = "", web = "", ports = "", os = "", upnp = ""; boolean ping; int ttl;
    }
    private final List<Host> hosts = new ArrayList<>();
    private final Map<String, String> oui = new HashMap<>();
    private LinearLayout list;
    private TextView status;
    private EditText from, to;
    private ProgressBar progress;
    private volatile ExecutorService pool;
    private String export = "";

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private static long number(String ip) throws IOException {
        if (!ip.matches("(\\d{1,3}\\.){3}\\d{1,3}")) throw new IOException("adresse");
        long n = 0;
        for (String p : ip.split("\\.")) { if (Integer.parseInt(p) > 255) throw new IOException("adresse"); n = n * 256 + Integer.parseInt(p); }
        return n;
    }

    private static String text(long n) { return (n >> 24 & 255) + "." + (n >> 16 & 255) + "." + (n >> 8 & 255) + "." + (n & 255); }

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
        setTitle("Scanner IP");
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(6), dp(12), 0);
        root.setBackgroundColor(0xfff4f8f6);
        String prefix = "192.168.1.";
        try {
            JSONArray nets = new JSONArray(Nets.list());
            if (nets.length() > 0) prefix = nets.getJSONObject(0).getString("net").replace("0/24", "");
        } catch (JSONException ignored) { }
        from = field(root, "Première adresse", prefix + "1");
        to = field(root, "Dernière adresse", prefix + "254");
        LinearLayout bar = new LinearLayout(this);
        String[] labels = {"▶ Scanner", "■ Arrêter", "⬇ Exporter"};
        int[] colors = {0xff0B6E4F, 0xffc62828, 0xff1565c0};
        Runnable[] actions = {new Runnable() { public void run() { start(); }}, new Runnable() { public void run() { stop(); }},
                new Runnable() { public void run() { export(); }}};
        for (int i = 0; i < 3; i++) {
            Button b = Pages.raised(this, labels[i], colors[i], actions[i]);
            b.setTextSize(13);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            lp.setMargins(dp(3), dp(6), dp(3), dp(6));
            bar.addView(b, lp);
        }
        root.addView(bar);
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        root.addView(progress);
        status = new TextView(this);
        status.setText("🟢 répond au ping · 🔵 ports ouverts sans ping. Les appareils muets sont masqués.");
        root.addView(status);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        ScrollView s = new ScrollView(this);
        s.addView(list);
        root.addView(s, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        try (BufferedReader r = new BufferedReader(new InputStreamReader(getAssets().open("oui.txt"), "UTF-8"))) {
            String line;
            while ((line = r.readLine()) != null) { int t = line.indexOf('\t'); if (t > 0) oui.put(line.substring(0, t), line.substring(t + 1)); }
        } catch (IOException ignored) { }
    }

    private void stop() { if (pool != null) pool.shutdownNow(); }

    @Override protected void onDestroy() { stop(); super.onDestroy(); }

    private void start() {
        final long a, b;
        try { a = number(from.getText().toString().trim()); b = number(to.getText().toString().trim()); }
        catch (IOException e) { status.setText("Adresses invalides."); return; }
        if (b < a || b - a > 1023) { status.setText("Plage de 1 à 1024 adresses."); return; }
        if (pool != null && !pool.isTerminated()) return;
        hosts.clear();
        list.removeAllViews();
        progress.setMax((int) (b - a + 1));
        progress.setProgress(0);
        status.setText("Analyse en cours…");
        final ExecutorService current = Executors.newFixedThreadPool(32);
        pool = current;
        for (long n = a; n <= b; n++) {
            final long key = n;
            current.execute(new Runnable() { public void run() {
                final Host h = check(key);
                runOnUiThread(new Runnable() { public void run() {
                    if (pool != current) return;
                    progress.incrementProgressBy(1);
                    if (h != null) add(h);
                    if (progress.getProgress() == progress.getMax()) enrich(current);
                }});
            }});
        }
        current.shutdown();
    }

    private Host check(long key) {
        Host h = new Host();
        h.key = key;
        h.ip = text(key);
        try {
            java.lang.Process p = new ProcessBuilder("/system/bin/ping", "-c", "1", "-W", "1", h.ip).redirectErrorStream(true).start();
            ByteArrayOutputStream reply = new ByteArrayOutputStream();
            try (InputStream in = p.getInputStream()) { Installer.copy(in, reply); }
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("ttl=(\\d+)").matcher(reply.toString());
            if (m.find()) h.ttl = Integer.parseInt(m.group(1));
            h.ping = p.waitFor() == 0;
        } catch (Exception ignored) { }
        for (int port : PORTS) {
            if (Thread.currentThread().isInterrupted()) return null;
            try (Socket s = new Socket()) {
                s.connect(new InetSocketAddress(h.ip, port), h.ping ? 500 : 250);
                h.ports += (h.ports.isEmpty() ? "" : ",") + port;
            } catch (IOException closed) { }
        }
        if (!h.ping && h.ports.isEmpty()) return null;
        netbios(h);
        if (h.name.isEmpty()) mdns(h);
        if (h.name.isEmpty()) {
            try {
                String n = InetAddress.getByName(h.ip).getCanonicalHostName();
                if (!n.equals(h.ip)) h.name = n;
            } catch (IOException ignored) { }
        }
        if (("," + h.ports + ",").contains(",80,")) web(h);
        h.os = system(h);
        return h;
    }

    private void vendor(Host h) {
        if (h.mac.length() < 8) return;
        String v = oui.get(h.mac.substring(0, 8).replace(":", "").toUpperCase(Locale.ROOT));
        boolean random = (Integer.parseInt(h.mac.substring(0, 2), 16) & 2) != 0;
        h.vendor = v != null ? v : random ? "Adresse privée (aléatoire)" : "";
    }

    /** Sans adresse MAC : marque lue dans les annonces UPnP, la page web, ou déduite des ports. */
    private static String announced(Host h) {
        String t = (h.upnp + " " + h.web + " " + h.name).toLowerCase(Locale.ROOT), p = "," + h.ports + ",";
        for (String brand : new String[] {"TP-Link", "MikroTik", "Ubiquiti", "Cudy", "Grandstream", "Tenda", "Wavlink", "Comfast",
                "Huawei", "D-Link", "Netgear", "Linksys", "Hikvision", "Dahua", "Canon", "Epson", "Brother", "Samsung", "Xiaomi"})
            if (t.contains(brand.toLowerCase(Locale.ROOT))) return brand + " (annoncé par l'appareil)";
        if (p.contains(",8291,") || p.contains(",8728,")) return "MikroTik (déduit des ports)";
        if (p.contains(",62078,")) return "Apple (déduit des ports)";
        return "";
    }

    /** Estimation d'après le TTL, les ports ouverts et les annonces : ce n'est pas une certitude. */
    private static String system(Host h) {
        String p = "," + h.ports + ",", t = (h.web + " " + h.upnp + " " + h.name).toLowerCase(Locale.ROOT);
        if (p.contains(",8291,") || p.contains(",8728,") || t.contains("routeros")) return "RouterOS (MikroTik)";
        if (t.contains("airos") || t.contains("ubnt")) return "airOS (Ubiquiti)";
        if (p.contains(",62078,") || t.contains("iphone") || t.contains("ipad")) return "iOS";
        if (t.contains("android") || p.contains(",5555,")) return "Android";
        if (t.contains("windows") || p.contains(",445,") && h.ttl > 64 && h.ttl <= 128) return "Windows";
        if (p.contains(",9100,") || p.contains(",631,")) return "Imprimante";
        if (h.ttl > 64 && h.ttl <= 128) return "Windows (d'après TTL)";
        if (h.ttl > 128) return "Équipement réseau (d'après TTL)";
        if (h.ttl > 0) return "Linux, Android, iOS ou embarqué (TTL " + h.ttl + ")";
        return "";
    }

    /** Nom annoncé par l'appareil lui-même (mDNS, requête inverse). */
    private void mdns(Host h) {
        try (DatagramSocket s = new DatagramSocket()) {
            s.setSoTimeout(500);
            ByteArrayOutputStream q = new ByteArrayOutputStream();
            q.write(new byte[] {0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0});
            String[] b = h.ip.split("\\.");
            for (String label : new String[] {b[3], b[2], b[1], b[0], "in-addr", "arpa"}) { q.write(label.length()); q.write(label.getBytes("US-ASCII")); }
            q.write(new byte[] {0, 0, 12, (byte) 0x80, 1});
            byte[] data = q.toByteArray();
            s.send(new DatagramPacket(data, data.length, InetAddress.getByName(h.ip), 5353));
            DatagramPacket r = new DatagramPacket(new byte[1500], 1500);
            s.receive(r);
            byte[] d = r.getData();
            for (int i = 12; i + 12 < r.getLength(); i++) {
                if (d[i] != 0 || d[i + 1] != 12 || d[i + 2] != 0 && d[i + 2] != (byte) 0x80 || d[i + 3] != 1) continue;
                int at = i + 10;
                if (at >= r.getLength() || d[at] <= 0 || at + 1 + d[at] > r.getLength()) continue;
                h.name = new String(d, at + 1, d[at], "UTF-8");
                return;
            }
        } catch (IOException ignored) { }
    }

    /** Table des voisins du téléphone : disponible sur certaines versions d'Android seulement. */
    private Map<String, String> neighbours() {
        Map<String, String> table = new HashMap<>();
        java.util.regex.Pattern line = java.util.regex.Pattern.compile("^(\\d+\\.\\d+\\.\\d+\\.\\d+)\\s.*?([0-9a-fA-F]{2}(:[0-9a-fA-F]{2}){5})");
        for (String[] cmd : new String[][] {{"/system/bin/ip", "neigh", "show"}, {"/system/bin/cat", "/proc/net/arp"}}) {
            try {
                java.lang.Process p = new ProcessBuilder(cmd).start();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                    String s;
                    while ((s = r.readLine()) != null) {
                        java.util.regex.Matcher m = line.matcher(s);
                        if (m.find() && !m.group(2).equals("00:00:00:00:00:00")) table.put(m.group(1), m.group(2).toUpperCase(Locale.ROOT));
                    }
                }
            } catch (IOException ignored) { }
        }
        return table;
    }

    /** Modèle et système annoncés en UPnP, et adresses MAC des routeurs MikroTik/Ubiquiti. */
    private Map<String, String> upnp() {
        Map<String, String> found = new HashMap<>();
        try (DatagramSocket s = new DatagramSocket()) {
            s.setSoTimeout(400);
            byte[] q = ("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: ssdp:all\r\n\r\n").getBytes("US-ASCII");
            s.send(new DatagramPacket(q, q.length, InetAddress.getByName("239.255.255.250"), 1900));
            for (long end = System.currentTimeMillis() + 2500; System.currentTimeMillis() < end;) {
                DatagramPacket p = new DatagramPacket(new byte[2048], 2048);
                try { s.receive(p); } catch (SocketTimeoutException e) { continue; }
                for (String l : new String(p.getData(), 0, p.getLength(), "UTF-8").split("\r\n"))
                    if (l.regionMatches(true, 0, "SERVER:", 0, 7)) found.put(p.getAddress().getHostAddress(), l.substring(7).trim());
            }
        } catch (IOException ignored) { }
        return found;
    }

    /** Complète les fiches une fois le balayage terminé. */
    private void enrich(final ExecutorService current) {
        status.setText(hosts.size() + " appareil(s). Recherche des adresses MAC…");
        new Thread(new Runnable() { public void run() {
            final Map<String, String> macs = neighbours(), servers = upnp();
            runOnUiThread(new Runnable() { public void run() {
                if (pool != current) return;
                int known = 0;
                for (int i = 0; i < hosts.size(); i++) {
                    Host h = hosts.get(i);
                    if (macs.containsKey(h.ip)) h.mac = macs.get(h.ip);
                    if (servers.containsKey(h.ip)) h.upnp = servers.get(h.ip);
                    vendor(h);
                    h.os = system(h);
                    if (h.vendor.isEmpty() || h.vendor.startsWith("Adresse privée")) {
                        String guess = announced(h);
                        if (!guess.isEmpty()) h.vendor = guess;
                    }
                    if (!h.mac.isEmpty()) known++;
                    ((TextView) list.getChildAt(i)).setText((h.ping ? "🟢  " : "🔵  ") + describe(h));
                }
                status.setText(hosts.size() + " appareil(s), " + known + " adresse(s) MAC."
                        + (macs.isEmpty() ? " Ce téléphone refuse l'accès à la table ARP." : ""));
            }});
        }}).start();
    }

    /** NetBIOS donne le nom et l'adresse MAC des machines Windows et Samba. */
    private void netbios(Host h) {
        byte[] q = new byte[50];
        q[1] = 1; q[5] = 1; q[12] = 32; q[13] = 'C'; q[14] = 'K';
        for (int i = 15; i < 45; i++) q[i] = 'A';
        q[47] = 0x21; q[49] = 1;
        try (DatagramSocket s = new DatagramSocket()) {
            s.setSoTimeout(400);
            s.send(new DatagramPacket(q, q.length, InetAddress.getByName(h.ip), 137));
            DatagramPacket r = new DatagramPacket(new byte[1024], 1024);
            s.receive(r);
            byte[] d = r.getData();
            int count = d[56] & 255, end = 57 + count * 18;
            if (count == 0 || end + 6 > r.getLength()) return;
            h.name = new String(d, 57, 15, "US-ASCII").trim();
            h.mac = mac(d, end);
        } catch (IOException ignored) { }
    }

    private static String mac(byte[] d, int i) {
        return String.format("%02X:%02X:%02X:%02X:%02X:%02X", d[i] & 255, d[i + 1] & 255, d[i + 2] & 255, d[i + 3] & 255, d[i + 4] & 255, d[i + 5] & 255);
    }

    private void web(Host h) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL("http://" + h.ip + "/").openConnection();
            c.setConnectTimeout(800);
            c.setReadTimeout(1200);
            c.setInstanceFollowRedirects(false);
            String server = c.getHeaderField("Server"), title = "";
            try (InputStream in = c.getInputStream()) {
                byte[] b = new byte[8192];
                int total = 0, n;
                while (total < b.length && (n = in.read(b, total, b.length - total)) > 0) total += n;
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?is)<title>(.*?)</title>").matcher(new String(b, 0, total, "UTF-8"));
                if (m.find()) title = m.group(1).trim();
            } catch (IOException ignored) { }
            h.web = (title + (server == null ? "" : " [" + server + "]")).replaceAll("\\s+", " ").trim();
        } catch (IOException ignored) { }
    }

    /** « 139,445 » devient « 139 (partage Windows) · 445 (partage de fichiers) ». */
    private static String services(String ports) {
        StringBuilder out = new StringBuilder();
        for (String p : ports.split(",")) {
            String name = "";
            switch (Integer.parseInt(p)) {
                case 22: name = "SSH"; break;
                case 23: name = "Telnet"; break;
                case 53: name = "DNS"; break;
                case 80: case 8080: name = "page web"; break;
                case 443: name = "web sécurisé"; break;
                case 139: name = "partage Windows"; break;
                case 445: name = "partage de fichiers"; break;
                case 554: name = "vidéo, caméra"; break;
                case 631: case 9100: name = "impression"; break;
                case 5000: case 7000: name = "multimédia ou web"; break;
                case 5555: name = "débogage Android"; break;
                case 8291: name = "WinBox"; break;
                case 8728: name = "API MikroTik"; break;
                case 62078: name = "synchronisation iPhone/iPad"; break;
            }
            if (out.length() > 0) out.append("  ·  ");
            out.append(p).append(" (").append(name).append(')');
        }
        return out.toString();
    }

    private String describe(Host h) {
        String s = h.ip + (h.name.isEmpty() ? "" : "  ·  " + h.name);
        s += "\nMAC : " + (h.mac.isEmpty() ? "non disponible" : h.mac);
        s += "\nFabricant : " + (h.vendor.isEmpty() ? "inconnu" : h.vendor);
        s += "\nSystème (estimé) : " + (h.os.isEmpty() ? "inconnu" : h.os);
        s += "\nPorts ouverts : " + (h.ports.isEmpty() ? "aucun des ports testés" : services(h.ports));
        if (!h.web.isEmpty()) s += "\nWeb : " + h.web;
        if (!h.upnp.isEmpty()) s += "\nUPnP : " + h.upnp;
        return s;
    }

    private void add(final Host h) {
        int at = 0;
        while (at < hosts.size() && hosts.get(at).key < h.key) at++;
        hosts.add(at, h);
        TextView row = new TextView(this);
        row.setText((h.ping ? "🟢  " : "🔵  ") + describe(h));
        row.setTextColor(0xff16352a);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(0xffffffff);
        g.setCornerRadius(dp(14));
        row.setBackground(g);
        row.setElevation(dp(3));
        row.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { actions(h); }});
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(2), dp(4), dp(2), dp(4));
        list.addView(row, at, lp);
    }

    private void actions(final Host h) {
        new AlertDialog.Builder(this).setTitle(h.ip).setItems(new String[] {"Ouvrir l'interface web", "Ouvrir en HTTPS", "Copier les informations"},
            new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int i) {
                    if (i < 2) startActivity(new Intent(Scanner.this, WebFig.class).putExtra("url", (i == 0 ? "http://" : "https://") + h.ip));
                    else ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("IP", describe(h)));
                }
            }).show();
    }

    private static String xml(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace("\"", "&quot;"); }

    private static String csv(String s) {
        if (!s.isEmpty() && "=+-@".indexOf(s.charAt(0)) >= 0) s = "'" + s;
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    private void export() {
        if (hosts.isEmpty()) { status.setText("Lancez d'abord un scan."); return; }
        new AlertDialog.Builder(this).setTitle("Format").setItems(new String[] {"CSV", "TXT", "XML"}, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int f) {
                StringBuilder o = new StringBuilder(f == 0 ? "IP;Ping;Nom;MAC;Fabricant;Ports;Web;Systeme\n" : f == 2 ? "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<scan>\n" : "");
                for (Host h : hosts) {
                    if (f == 0) o.append(h.ip).append(';').append(h.ping ? "oui" : "non").append(';').append(csv(h.name)).append(';').append(h.mac)
                            .append(';').append(csv(h.vendor)).append(';').append(csv(h.ports)).append(';').append(csv(h.web)).append(';').append(csv(h.os)).append('\n');
                    else if (f == 1) o.append(describe(h)).append("\n\n");
                    else o.append("<host ip=\"").append(h.ip).append("\" name=\"").append(xml(h.name)).append("\" mac=\"").append(h.mac)
                            .append("\" vendor=\"").append(xml(h.vendor)).append("\" ports=\"").append(h.ports).append("\" os=\"").append(xml(h.os)).append("\" web=\"").append(xml(h.web)).append("\"/>\n");
                }
                export = f == 2 ? o.append("</scan>\n").toString() : o.toString();
                startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType(f == 0 ? "text/csv" : f == 1 ? "text/plain" : "text/xml")
                        .putExtra(Intent.EXTRA_TITLE, "scan-ip" + (f == 0 ? ".csv" : f == 1 ? ".txt" : ".xml")), 1);
            }
        }).show();
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        if (result != RESULT_OK || data == null) return;
        try (OutputStream o = getContentResolver().openOutputStream(data.getData(), "wt")) {
            o.write(export.getBytes("UTF-8"));
            status.setText("Résultats enregistrés.");
        } catch (IOException e) { status.setText("Échec : " + e.getMessage()); }
    }
}
