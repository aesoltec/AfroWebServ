package com.aesoltec.AfroWebServ;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.print.PrintManager;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;

public class MainActivity extends Activity {
    private static final int SAVE = 1, RESTORE = 2, UPLOAD = 3, IMPORT = 4;
    private LinearLayout sites;
    private static final int EXPORT = 5;
    private String pendingExport;
    private String wanted = "";
    private ScrollView info;
    private Pages pages;
    private LinearLayout nav;
    private final TextView[] tabs = new TextView[3];
    private int retries;
    private final Handler handler = new Handler();
    private LinearLayout home, browser;
    private TextView status;
    private Button toggle;
    private String listed = "";
    private WebView web;
    private ValueCallback<Uri[]> upload;

    private final Runnable refresh = new Runnable() {
        public void run() {
            boolean on = PhpService.port > 0;
            status.setTextColor(on ? 0xffc9ffe6 : 0xffffe08a);
            status.setText(on ? "● Serveur actif\n" + url() : PhpService.error != null ? PhpService.error : "Serveur arrêté");
            toggle.setText(on ? "Arrêter le serveur" : "Démarrer le serveur");
            showSites(on);
            handler.postDelayed(this, 500);
        }
    };

    private String url() { return "http://127.0.0.1:" + PhpService.port + "/"; }

    private android.graphics.drawable.GradientDrawable surface(int color, int radius) {
        android.graphics.drawable.GradientDrawable g = box(color, color, radius);
        g.setStroke(dp(1), 0xffdfe9e4);
        return g;
    }

    private TextView label(String text, int size, int color) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private Button button(LinearLayout parent, String text, final Runnable action) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(0xff0B6E4F);
        b.setTextSize(14);
        b.setStateListAnimator(null);
        b.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x33F2A900), surface(0xffffffff, 16), null));
        boolean column = parent.getOrientation() == LinearLayout.VERTICAL;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(column ? -1 : 0, column ? -2 : -1, column ? 0 : 1);
        lp.setMargins(dp(5), dp(5), dp(5), dp(5));
        b.setMinHeight(dp(52));
        b.setLayoutParams(lp);
        b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { action.run(); } });
        parent.addView(b);
        return b;
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        FrameLayout frame = new FrameLayout(this);
        frame.setFitsSystemWindows(true);
        frame.setBackgroundColor(0xfff4f8f6);
        getWindow().setStatusBarColor(0xff0B6E4F);

        home = new LinearLayout(this);
        home.setOrientation(LinearLayout.VERTICAL);
        home.setPadding(dp(14), dp(14), dp(14), dp(24));
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(16), dp(20), dp(16), dp(12));
        hero.setBackground(box(0xff0B6E4F, 0xff17a673, 24));
        TextView title = label("AfroWebServ", 28, 0xffffffff);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setPadding(dp(5), 0, 0, 0);
        TextView subtitle = label("Gestion MikroTik · par AESOLTEC", 13, 0xffd6f5e8);
        subtitle.setPadding(dp(5), 0, 0, dp(14));
        status = label("", 15, 0xffffffff);
        status.setPadding(dp(5), 0, 0, dp(8));
        ImageView mark = new ImageView(this);
        mark.setImageResource(getApplicationInfo().icon == 0 ? 0 : getResources().getIdentifier("logo_mark", "drawable", getPackageName()));
        hero.addView(mark, new LinearLayout.LayoutParams(dp(64), dp(64)));
        hero.addView(title);
        hero.addView(subtitle);
        hero.addView(status);
        toggle = button(hero, "", new Runnable() { public void run() {
            if (PhpService.port > 0) stopService(new Intent(MainActivity.this, PhpService.class));
            else start();
        }});
        home.addView(hero);
        TextView section = label("Mes Mikhmon", 18, 0xff16352a);
        section.setTypeface(null, android.graphics.Typeface.BOLD);
        section.setPadding(dp(5), dp(20), 0, dp(4));
        home.addView(section);
        sites = new LinearLayout(this);
        sites.setOrientation(LinearLayout.VERTICAL);
        home.addView(sites);
        TextView tools = label("Outils", 18, 0xff16352a);
        tools.setTypeface(null, android.graphics.Typeface.BOLD);
        tools.setPadding(dp(5), dp(18), 0, dp(4));
        home.addView(tools);
        LinearLayout first = new LinearLayout(this), second = new LinearLayout(this);
        home.addView(first);
        home.addView(second);
        button(first, "＋\nAjouter (ZIP)", new Runnable() { public void run() { pick(IMPORT); }});
        button(first, "⬆\nSauvegarder", new Runnable() { public void run() {
            askPassword("Mot de passe de la sauvegarde (8 caractères minimum)", new Runnable() { public void run() {
                if (password.length() < 8) { toast("8 caractères minimum"); return; }
                launch(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE, "afrowebserv-routeurs.aws"), SAVE);
            }});
        }});
        button(second, "⬇\nRestaurer", new Runnable() { public void run() { pick(RESTORE); }});
        button(second, "⚡\nGarder actif", new Runnable() { public void run() { keepAlive(); }});
        TextView help = new TextView(this);
        help.setTextColor(0xff5b6f66);
        help.setPadding(dp(5), 0, dp(5), 0);
        help.setText("\nConnectez-vous avec vos identifiants Mikhmon habituels.\n\nSaisissez l'adresse IP du routeur MikroTik (pas son nom de domaine) et activez le service API sur le routeur.");
        home.addView(help);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(home);

        browser = new LinearLayout(this);
        browser.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(this);
        bar.setPadding(dp(6), dp(2), dp(6), dp(2));
        button(bar, "⌂ Accueil", new Runnable() { public void run() { browser.setVisibility(View.GONE); nav.setVisibility(View.VISIBLE); listed = ""; }});
        button(bar, "↻ Actualiser", new Runnable() { public void run() { web.reload(); }});
        button(bar, "⎙ Imprimer", new Runnable() { public void run() {
            PrintManager pm = (PrintManager) getSystemService(PRINT_SERVICE);
            pm.print("Mikhmon", web.createPrintDocumentAdapter("Mikhmon"), null);
        }});
        browser.addView(bar);
        final ProgressBar loading = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        browser.addView(loading, new LinearLayout.LayoutParams(-1, 12));

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setAllowFileAccess(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public void onReceivedError(final WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame() && "127.0.0.1".equals(r.getUrl().getHost()) && retries++ < 5) {
                    final String again = r.getUrl().toString();
                    if (PhpService.port == 0) start();
                    handler.postDelayed(new Runnable() { public void run() { v.loadUrl(again); } }, 800);
                }
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if ("127.0.0.1".equals(r.getUrl().getHost())) return false;
                launch(new Intent(Intent.ACTION_VIEW, r.getUrl()), 0);
                return true;
            }
        });
        web.addJavascriptInterface(new Object() {
            @JavascriptInterface public void save(final String name, final String content) {
                runOnUiThread(new Runnable() { public void run() {
                    pendingExport = content;
                    launch(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType(name.endsWith(".csv") ? "text/csv" : "application/json").putExtra(Intent.EXTRA_TITLE, name), EXPORT);
                }});
            }
            @JavascriptInterface public String networks() { return Nets.list(); }
            @JavascriptInterface public void print() {
                runOnUiThread(new Runnable() { public void run() {
                    ((PrintManager) getSystemService(PRINT_SERVICE)).print("Tickets", web.createPrintDocumentAdapter("Tickets"), null);
                }});
            }
        }, "Afro");
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int p) {
                loading.setProgress(p);
                loading.setVisibility(p < 100 ? View.VISIBLE : View.INVISIBLE);
                if (p == 100) v.evaluateJavascript("window.print=function(){Afro.print()}", null);
            }
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (upload != null) upload.onReceiveValue(null);
                upload = cb;
                launch(p.createIntent(), UPLOAD);
                return true;
            }
        });
        browser.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        browser.setBackgroundColor(0xffe8f1ed);
        browser.setVisibility(View.GONE);

        frame.addView(scroll);
        frame.addView(browser);
        info = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(14), dp(16), dp(24));
        info.addView(content);
        info.setBackgroundColor(0xfff4f8f6);
        info.setVisibility(View.GONE);
        pages = new Pages(this, content);
        frame.addView(info, 1);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(0xffffffff);
        frame.setFitsSystemWindows(false);
        root.addView(frame, new LinearLayout.LayoutParams(-1, 0, 1));
        nav = new LinearLayout(this);
        String[] labels = {"⌂\nAccueil", "⚒\nOutils", "•••\nPlus"};
        final String[] targets = {"", "outils", "plus"};
        for (int n = 0; n < 3; n++) {
            final int index = n;
            tabs[n] = label(labels[n], 13, 0xff5b6f66);
            tabs[n].setGravity(Gravity.CENTER);
            tabs[n].setPadding(0, dp(6), 0, dp(8));
            tabs[n].setOnClickListener(new View.OnClickListener() { public void onClick(View v) { tab(targets[index]); }});
            nav.addView(tabs[n], new LinearLayout.LayoutParams(0, -2, 1));
        }
        root.addView(nav);
        setContentView(root);
        tab("");
        start();
    }

    private void start() { startForegroundService(new Intent(this, PhpService.class)); }

    private void keepAlive() {
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm.isIgnoringBatteryOptimizations(getPackageName())) {
            toast("Déjà autorisé. Sur Xiaomi, Tecno ou Infinix, activez aussi le démarrage automatique dans les réglages de l'application.");
            launch(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())), 0);
        } else {
            launch(new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName())), 0);
        }
    }

    private void tab(String page) {
        info.setVisibility(page.isEmpty() ? View.GONE : View.VISIBLE);
        if (!page.isEmpty()) pages.show(page);
        int active = page.isEmpty() ? 0 : page.equals("outils") ? 1 : 2;
        for (int n = 0; n < 3; n++) {
            tabs[n].setTextColor(n == active ? 0xff0B6E4F : 0xff5b6f66);
            tabs[n].setTypeface(null, n == active ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        }
    }

    void openBox() {
        if (PhpService.port == 0) { toast("Démarrez d'abord le serveur"); return; }
        retries = 0;
        web.clearHistory();
        web.loadUrl(url() + "afrobox.php");
        browser.setVisibility(View.VISIBLE);
        nav.setVisibility(View.GONE);
    }

    private File root() { return new File(getFilesDir(), "htdocs"); }

    private void showSites(boolean on) {
        StringBuilder key = new StringBuilder().append(on);
        for (File f : Installer.sites(root())) key.append(f.getName()).append('|');
        if (key.toString().equals(listed)) return;
        listed = key.toString();
        sites.removeAllViews();
        for (File f : Installer.sites(root())) if (defaultPassword(f)) {
            TextView warning = label("⚠ Un Mikhmon utilise encore le mot de passe 1234. Les autres applications du téléphone peuvent y accéder : changez-le.", 13, 0xff8a4b00);
            warning.setPadding(dp(10), dp(6), dp(10), dp(6));
            sites.addView(warning);
            break;
        }
        for (final File f : Installer.sites(root())) {
            card(f, on);
        }
    }

    private static boolean defaultPassword(File site) {
        try (BufferedReader r = new BufferedReader(new FileReader(new File(site, "include/config.php")))) {
            String line;
            while ((line = r.readLine()) != null) if (line.contains("mikhmon>|>aWNlbA==")) return true;
        } catch (IOException ignored) { }
        return false;
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private android.graphics.drawable.GradientDrawable box(int from, int to, int radius) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR, new int[] {from, to});
        g.setCornerRadius(dp(radius));
        return g;
    }

    private void card(final File f, boolean on) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(12), dp(6), dp(12));
        row.setBackground(surface(0xffffffff, 18));
        TextView badge = new TextView(this);
        badge.setText("M");
        badge.setTextSize(20);
        badge.setTypeface(null, android.graphics.Typeface.BOLD);
        badge.setTextColor(0xffffffff);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(box(0xff0B6E4F, 0xffF2A900, 14));
        row.addView(badge, dp(46), dp(46));
        TextView name = new TextView(this);
        name.setText(f.getName() + (on ? "\nToucher pour ouvrir" : "\nServeur arrêté"));
        name.setTextColor(0xff16352a);
        name.setTextSize(16);
        name.setPadding(dp(14), 0, 0, 0);
        row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        TextView more = new TextView(this);
        more.setText("⋮");
        more.setTextSize(26);
        more.setTextColor(0xffF2A900);
        more.setPadding(dp(16), dp(6), dp(16), dp(6));
        more.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { manage(f); }});
        row.addView(more);
        row.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (PhpService.port > 0) showWeb(f.getName()); else toast("Démarrez d'abord le serveur");
        }});
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(4), dp(6), dp(4), dp(6));
        sites.addView(row, lp);
    }

    private void manage(final File f) {
        new AlertDialog.Builder(this).setTitle(f.getName())
            .setItems(new String[] {"Renommer", "Mettre à jour avec un ZIP", "Supprimer"}, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int which) {
                    if (which == 1) {
                        toast("Le ZIP doit contenir un dossier nommé " + f.getName() + ". Sauvegardez d'abord vos routeurs.");
                        pick(IMPORT);
                        return;
                    }
                    final EditText input = which == 0 ? new EditText(MainActivity.this) : null;
                    if (input != null) input.setText(f.getName());
                    new AlertDialog.Builder(MainActivity.this)
                        .setTitle(input == null ? "Supprimer " + f.getName() + " et ses routeurs ?" : "Nouveau nom")
                        .setView(input)
                        .setNegativeButton("Annuler", null)
                        .setPositiveButton(input == null ? "Supprimer" : "Renommer", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d2, int w) {
                                try {
                                    Installer.change(root(), f, input == null ? null : input.getText().toString().trim());
                                    listed = "";
                                } catch (IOException e) { toast(e.getMessage()); }
                            }
                        }).show();
                }
            }).show();
    }

    private void showWeb(String name) {
        retries = 0;
        web.clearHistory();
        web.loadUrl(url() + Uri.encode(name) + "/");
        browser.setVisibility(View.VISIBLE);
        nav.setVisibility(View.GONE);
    }

    private void pick(int code) {
        launch(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), code);
    }

    private void launch(Intent i, int code) {
        try {
            if (code == 0) startActivity(i); else startActivityForResult(i, code);
        } catch (ActivityNotFoundException e) {
            toast("Aucune application disponible pour cette action");
            if (code == UPLOAD && upload != null) { upload.onReceiveValue(null); upload = null; }
        }
    }

    private void toast(String t) { Toast.makeText(this, t, Toast.LENGTH_LONG).show(); }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        if (code == UPLOAD) {
            if (upload != null) upload.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data));
            upload = null;
            return;
        }
        if (result != RESULT_OK || data == null) return;
        if (code == EXPORT) {
            try (OutputStream out = getContentResolver().openOutputStream(data.getData(), "wt")) {
                out.write(pendingExport.getBytes("UTF-8"));
                toast("Fichier exporté");
            } catch (Exception e) { toast("Échec : " + e.getMessage()); }
            pendingExport = null;
            return;
        }
        final int action = code;
        if (action == RESTORE) {
            askPassword("Mot de passe (laisser vide pour une ancienne sauvegarde ZIP)", new Runnable() { public void run() { transfer(action, data.getData()); }});
            return;
        }
        transfer(action, data.getData());
    }

    private String password = "";

    private void askPassword(String title, final Runnable then) {
        final EditText input = new EditText(this);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        new AlertDialog.Builder(this).setTitle(title).setView(input).setNegativeButton("Annuler", null)
            .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { password = input.getText().toString(); then.run(); }
            }).show();
    }

    private void transfer(final int action, final Uri source) {
        final Uri uri = source;
        toast("Patientez…");
        new Thread(new Runnable() {
            public void run() {
                String message;
                try {
                    File work = new File(getFilesDir(), "travail");
                    if (action == SAVE) {
                        try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                            ByteArrayOutputStream plain = new ByteArrayOutputStream();
                            Installer.backup(root(), plain);
                            out.write(Vault.seal(plain.toByteArray(), password));
                        }
                        message = "Sauvegarde enregistrée. Gardez ce fichier en lieu sûr.";
                    } else {
                        try (InputStream in = getContentResolver().openInputStream(uri)) {
                            if (action == IMPORT) {
                                int n = Installer.importSites(in, root(), work);
                                if (n > 0) Installer.addons(MainActivity.this, root());
                                message = n > 0 ? n + " dossier(s) Mikhmon ajouté(s)" : "Aucun Mikhmon trouvé dans ce ZIP";
                            } else {
                                ByteArrayOutputStream all = new ByteArrayOutputStream();
                                Installer.copy(in, all);
                                byte[] bytes = all.toByteArray();
                                if (Vault.encrypted(bytes)) bytes = Vault.open(bytes, password);
                                message = Installer.restore(new ByteArrayInputStream(bytes), root(), work) + " configuration(s) restaurée(s)";
                            }
                        }
                    }
                } catch (Exception e) {
                    message = e instanceof javax.crypto.AEADBadTagException ? "Mot de passe incorrect ou fichier abîmé" : "Échec : " + e.getMessage();
                }
                final String text = message;
                runOnUiThread(new Runnable() { public void run() { toast(text); } });
            }
        }).start();
    }

    @Override public void onBackPressed() {
        if (browser.getVisibility() != View.VISIBLE && info.getVisibility() == View.VISIBLE) {
            String p = pages.current;
            tab(p.equals("plus") || p.equals("outils") ? "" : "plus");
            return;
        }
        if (browser.getVisibility() != View.VISIBLE) super.onBackPressed();
        else if (web.canGoBack()) web.goBack();
        else { browser.setVisibility(View.GONE); nav.setVisibility(View.VISIBLE); listed = ""; }
    }

    @Override protected void onResume() { super.onResume(); handler.post(refresh); }
    @Override protected void onPause() { super.onPause(); handler.removeCallbacks(refresh); }
}
