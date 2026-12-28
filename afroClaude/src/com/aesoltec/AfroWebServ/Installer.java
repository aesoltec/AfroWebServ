package com.aesoltec.AfroWebServ;

import android.content.Context;
import java.io.*;
import java.util.*;
import java.util.zip.*;

class Installer {
    /** Copie Mikhmon au premier lancement. Les réglages existants ne sont jamais écrasés. */
    static synchronized void install(Context c, File root) throws IOException {
        File done = new File(root, ".installed");
        String version = "7";
        if (done.exists()) {
            try (BufferedReader r = new BufferedReader(new FileReader(done))) {
                if (version.equals(r.readLine())) return;
            }
        }
        Brand.repair(c, root);
        boolean upgrade = done.exists();
        boolean newAio = !new File(root, "MIKHMON-AIO").exists();
        String base = root.getCanonicalPath() + File.separator;
        Set<String> removedNow = new HashSet<>();
        for (String n : removed(root)) removedNow.add(Brand.folder(n));
        try (ZipInputStream zip = new ZipInputStream(c.getAssets().open("htdocs.zip"))) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                File out = new File(root, e.getName());
                if (!out.getCanonicalPath().startsWith(base)) throw new IOException("archive invalide");
                if (removedNow.contains(e.getName().split("/")[0])) continue;
                if (e.isDirectory()) { out.mkdirs(); continue; }
                if (out.exists() && (upgrade || e.getName().endsWith("include/config.php"))) continue;
                out.getParentFile().mkdirs();
                try (OutputStream o = new FileOutputStream(out)) { copy(zip, o); }
            }
        }
        // AIO reprend les routeurs actuels de la v7135 à sa création.
        File from = new File(root, "mikhmon-v7135/include/config.php");
        if (newAio && from.isFile() && new File(root, "MIKHMON-AIO/include").isDirectory())
            try (InputStream in = new FileInputStream(from);
                 OutputStream o = new FileOutputStream(new File(root, "MIKHMON-AIO/include/config.php"))) { copy(in, o); }
        try (OutputStream o = new FileOutputStream(done)) { o.write(version.getBytes("UTF-8")); }
    }

    /** Dossiers Mikhmon présents (ceux qui contiennent admin.php). */
    static List<File> sites(File root) {
        List<File> found = new ArrayList<>();
        File[] all = root.listFiles();
        if (all != null) for (File f : all) if (new File(f, "admin.php").isFile()) found.add(f);
        Collections.sort(found);
        return found;
    }

    static void unzip(InputStream source, File target) throws IOException {
        String base = target.getCanonicalPath() + File.separator;
        long total = 0;
        byte[] b = new byte[8192];
        try (ZipInputStream zip = new ZipInputStream(source)) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                File out = new File(target, e.getName());
                if (!out.getCanonicalPath().startsWith(base)) throw new IOException("archive invalide");
                if (e.isDirectory()) { out.mkdirs(); continue; }
                out.getParentFile().mkdirs();
                try (OutputStream o = new FileOutputStream(out)) {
                    int n;
                    while ((n = zip.read(b)) > 0) {
                        total += n;
                        if (total > 300_000_000L) throw new IOException("archive trop grande");
                        o.write(b, 0, n);
                    }
                }
            }
        }
    }

    private static void findSites(File dir, int depth, List<File> found) {
        if (new File(dir, "admin.php").isFile()) { found.add(dir); return; }
        File[] all = dir.listFiles();
        if (depth < 4 && all != null) for (File f : all) if (f.isDirectory()) findSites(f, depth + 1, found);
    }

    static void delete(File f) {
        File[] all = f.listFiles();
        if (all != null) for (File c : all) delete(c);
        f.delete();
    }

    /** Ajoute (ou remplace) les dossiers Mikhmon contenus dans un ZIP. */
    static int importSites(InputStream source, File root, File work) throws IOException {
        delete(work);
        work.mkdirs();
        try {
            unzip(source, work);
            List<File> found = new ArrayList<>();
            findSites(work, 0, found);
            for (File site : found) {
                String name = site.equals(work) ? "mikhmon-importe" : site.getName().replaceAll("[^A-Za-z0-9._-]", "-");
                if (name.startsWith(".")) name = "mikhmon-importe";
                File target = new File(root, name);
                File old = new File(work.getParentFile(), "ancien-" + name);
                delete(old);
                if (target.exists() && !target.renameTo(old)) throw new IOException("remplacement impossible");
                if (!site.renameTo(target)) {
                    old.renameTo(target);
                    throw new IOException("copie impossible");
                }
                delete(old);
            }
            return found.size();
        } finally {
            delete(work);
        }
    }

    static void backup(File root, OutputStream out) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (File site : sites(root)) {
                File config = new File(site, "include/config.php");
                if (!config.isFile()) continue;
                zip.putNextEntry(new ZipEntry(site.getName() + "/include/config.php"));
                try (InputStream in = new FileInputStream(config)) { copy(in, zip); }
                zip.closeEntry();
            }
        }
    }

    static int restore(InputStream source, File root, File work) throws IOException {
        delete(work);
        work.mkdirs();
        try {
            unzip(source, work);
            int count = 0;
            for (File site : sites(root)) {
                File saved = new File(work, site.getName() + "/include/config.php");
                for (String[] f : Brand.FOLDERS)
                    if (!saved.isFile() && f[1].equals(site.getName())) saved = new File(work, f[0] + "/include/config.php");
                if (!saved.isFile()) continue;
                try (InputStream in = new FileInputStream(saved);
                     OutputStream o = new FileOutputStream(new File(site, "include/config.php"))) { copy(in, o); }
                count++;
            }
            if (count == 0) throw new IOException("aucune sauvegarde reconnue");
            return count;
        } finally {
            delete(work);
        }
    }

    static Set<String> removed(File root) throws IOException {
        Set<String> names = new HashSet<>();
        File list = new File(root, ".removed");
        if (list.isFile())
            try (BufferedReader r = new BufferedReader(new FileReader(list))) {
                String line;
                while ((line = r.readLine()) != null) names.add(line);
            }
        return names;
    }

    /** Supprime (newName == null) ou renomme un Mikhmon ; l'ancien nom ne sera pas réinstallé. */
    static void change(File root, File site, String newName) throws IOException {
        String old = site.getName();
        if (newName == null) delete(site);
        else {
            File target = new File(root, newName);
            if (!newName.matches("[A-Za-z0-9_-]{1,40}") || target.exists() || !site.renameTo(target))
                throw new IOException("nom refusé ou déjà utilisé (lettres, chiffres, - et _)");
        }
        try (Writer w = new FileWriter(new File(root, ".removed"), true)) { w.write(old + "\n"); }
    }

    private static void copyAssetTree(Context c, String path, File target) throws IOException {
        String[] children = c.getAssets().list(path);
        if (children != null && children.length > 0) {
            if (!target.isDirectory() && !target.mkdirs()) throw new IOException("Impossible de créer " + target);
            for (String child : children) copyAssetTree(c, path + "/" + child, new File(target, child));
            return;
        }
        File parent = target.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) throw new IOException("Impossible de créer " + parent);
        try (InputStream in = c.getAssets().open(path); OutputStream out = new FileOutputStream(target)) { copy(in, out); }
    }

    static synchronized void addons(Context c, File root) throws IOException {
        for (String n : new String[] {"afro.php", "afro-grid.js", "scan.php", "afro-scan.js", "scanner.php", "afro-menu.js", "routers.php", "afro.css", "wizard.php", "schema.png", "hotspot.php", "md5.js", "afrobox.php"})
            try (InputStream in = c.getAssets().open(n); OutputStream o = new FileOutputStream(new File(root, n))) { copy(in, o); }
        copyAssetTree(c, "portail-hotspot", new File(root, "portail-hotspot"));
        for (File site : sites(root)) {
            securePpp(site);
            inject(new File(site, "include/menu.php"), "afro-menu.js");
            inject(new File(site, "voucher/print.php"), "afro-grid.js");
            inject(new File(site, "settings/settings.php"), "afro-scan.js");
        }
    }

    /** Remplace les anciennes pages PPP (non échappées, actions par simple lien) par le module sécurisé. */
    private static void securePpp(File site) throws IOException {
        if (!new File(site, "ppp").isDirectory()) return;
        for (String dir : new String[] {"ppp", "process"}) {
            File[] all = new File(site, dir).listFiles();
            if (all == null) continue;
            for (File f : all) {
                String n = f.getName().toLowerCase(Locale.ROOT);
                if (!n.endsWith(".php") || dir.equals("process") && !n.matches(".*(secret|ppp|pactive).*")) continue;
                String tab = n.contains("active") ? "actifs" : n.contains("profile") ? "profils" : n.startsWith("add") ? "edit" : "abonnes";
                String stub = "<script>location.replace('/afro.php?v=" + site.getName() + "&t=" + tab
                        + "&s='+encodeURIComponent(new URLSearchParams(location.search).get('session')||''))</script>";
                try (OutputStream o = new FileOutputStream(f)) { o.write(stub.getBytes("UTF-8")); }
            }
        }
    }

    private static void inject(File page, String script) throws IOException {
        if (!page.isFile()) return;
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (InputStream in = new FileInputStream(page)) { copy(in, b); }
        if (b.toString("ISO-8859-1").contains(script)) return;
        try (OutputStream o = new FileOutputStream(page, true)) {
            o.write(("\n<script src=\"/" + script + "\"></script>\n").getBytes("UTF-8"));
        }
    }

    static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) > 0) out.write(b, 0, n);
    }
}
