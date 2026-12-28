package com.aesoltec.AfroWebServ;

import android.content.Context;
import java.io.*;
import java.util.regex.Pattern;
import java.util.zip.*;

/** Répare les fichiers renommés par la version 5.1 (protection « You destroy MIKHMON »). */
class Brand {
    private static final Pattern NAME = Pattern.compile("(?<![$_\\-/.A-Za-z0-9])(MIKHMON|Mikhmon)(?![A-Za-z0-9_\\-/]|\\.[A-Za-z])");
    static final String[][] FOLDERS = {{"AESOLTEC-AIO", "MIKHMON-AIO"}, {"aesoltec-v3", "mikhmon-v3"},
            {"aesoltec-v7112", "mikhmon-v7112"}, {"aesoltec-v7135", "mikhmon-v7135"}, {"aesoltec-importe", "mikhmon-importe"}};

    static String folder(String name) {
        for (String[] f : FOLDERS) if (f[0].equals(name)) return f[1];
        return name;
    }

    private static byte[] read(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        Installer.copy(in, b);
        return b.toByteArray();
    }

    /** Texte tel que la 5.1 l'avait réécrit. */
    private static String renamed(String text) {
        String[] lines = text.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            String t = lines[i].trim();
            if (t.startsWith("*") || t.startsWith("//") || lines[i].contains("Copyright")) continue;
            lines[i] = NAME.matcher(lines[i].replace("Mikhmon AESOLTEC", "AESOLTEC")).replaceAll("AESOLTEC");
        }
        return String.join("\n", lines);
    }

    private static String bare(String text) {
        return text.replaceAll("\n<script src=\"/afro-[a-z]+\\.js\"></script>\n", "");
    }

    static void repair(Context c, File root) throws IOException {
        for (String[] f : FOLDERS) {
            File old = new File(root, f[0]), now = new File(root, f[1]);
            if (old.isDirectory() && !now.exists()) old.renameTo(now);
        }
        File done = new File(root, ".repaired");
        if (done.exists() || !new File(root, ".installed").exists()) return;
        byte[] logo;
        try (InputStream in = c.getAssets().open("logo.png")) { logo = read(in); }
        try (ZipInputStream zip = new ZipInputStream(c.getAssets().open("htdocs.zip"))) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                String n = e.getName();
                File f = new File(root, n);
                if (e.isDirectory() || n.endsWith("config.php") || !f.isFile()) continue;
                byte[] original = read(zip);
                byte[] now;
                try (InputStream in = new FileInputStream(f)) { now = read(in); }
                boolean restore = false;
                if (n.endsWith("img/favicon.png")) restore = java.util.Arrays.equals(now, logo);
                else if (n.endsWith(".php") || n.endsWith(".html")) {
                    String text = new String(original, "ISO-8859-1");
                    String expected = renamed(text);
                    restore = !expected.equals(text) && bare(new String(now, "ISO-8859-1")).equals(bare(expected));
                }
                if (restore) try (OutputStream o = new FileOutputStream(f)) { o.write(original); }
            }
        }
        new FileOutputStream(done).close();
    }
}
