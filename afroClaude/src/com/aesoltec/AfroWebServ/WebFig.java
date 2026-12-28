package com.aesoltec.AfroWebServ;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import android.view.KeyEvent;
import java.io.*;
import java.net.*;

/** Interface officielle du routeur (WebFig), dans un écran isolé : aucune passerelle JavaScript. */
public class WebFig extends Activity {
    private static final int UPLOAD = 1, SAVE = 2;
    private WebView web;
    private String host = "";
    private ValueCallback<Uri[]> upload;
    private byte[] download;

    private EditText address;
    private ProgressBar progress;

    private void button(LinearLayout bar, String label, final Runnable r) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(20);
        t.setTextColor(0xffffffff);
        t.setGravity(Gravity.CENTER);
        t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { r.run(); } });
        bar.addView(t, new LinearLayout.LayoutParams(0, (int) (46 * getResources().getDisplayMetrics().density), 1));
    }

    private void toast(String t) { Toast.makeText(this, t, Toast.LENGTH_LONG).show(); }

    private static String safe(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace("\"", "&quot;"); }

    private void message(String title, String body) {
        web.loadDataWithBaseURL(null, "<meta name=viewport content='width=device-width'><body style='font:16px sans-serif;background:#f4f8f6;color:#16352a;padding:24px'><h2>"
                + safe(title) + "</h2><p>" + safe(body) + "</p></body>", "text/html", "UTF-8", null);
    }

    /** Sans « http », cherche le port web ouvert avant de charger, pour ne jamais rester sur une page blanche. */
    private void go(String typed) {
        final String value = typed.trim();
        if (value.isEmpty()) return;
        final boolean explicit = value.startsWith("http://") || value.startsWith("https://");
        final Uri uri = Uri.parse(explicit ? value : "http://" + value);
        final String h = uri.getHost();
        if (h == null || h.isEmpty()) { toast("Adresse invalide"); return; }
        host = h;
        address.setText(value);
        getPreferences(0).edit().putString("router", value).apply();
        if (explicit || uri.getPort() > 0 || h.endsWith(".local")) { web.loadUrl(uri.toString()); return; }
        message("Connexion…", "Recherche de l'interface web de " + h);
        new Thread(new Runnable() { public void run() {
            String found = null;
            for (String[] c : new String[][] {{"http", "80"}, {"https", "443"}, {"http", "8080"}, {"https", "8443"}}) {
                try (Socket s = new Socket()) {
                    s.connect(new InetSocketAddress(h, Integer.parseInt(c[1])), 1500);
                    found = c[0] + "://" + h + ":" + c[1] + "/";
                    break;
                } catch (IOException closed) { }
            }
            final String url = found;
            runOnUiThread(new Runnable() { public void run() {
                if (!h.equals(host)) return;
                if (url != null) web.loadUrl(url);
                else message("Pas d'interface web", h + " ne répond sur aucun des ports 80, 443, 8080 ou 8443. L'appareil n'a peut-être pas de page web, "
                        + "son service « www » est désactivé, ou il faut activer le VPN ou changer de réseau.");
            }});
        }}).start();
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(0xff0B6E4F);
        getWindow().setStatusBarColor(0xff0B6E4F);
        LinearLayout top = new LinearLayout(this);
        address = new EditText(this);
        address.setSingleLine(true);
        address.setHint("Adresse IP du routeur ou de l'antenne");
        address.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        address.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        address.setTextSize(15);
        address.setPadding(24, 16, 24, 16);
        android.graphics.drawable.GradientDrawable field = new android.graphics.drawable.GradientDrawable();
        field.setColor(0xffffffff);
        field.setCornerRadius(40);
        address.setBackground(field);
        address.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int id, KeyEvent e) { go(address.getText().toString()); return true; }
        });
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(0, -2, 1);
        wide.setMargins(16, 12, 8, 4);
        top.addView(address, wide);
        TextView open = new TextView(this);
        open.setText("Aller");
        open.setTextColor(0xffffffff);
        open.setTypeface(null, android.graphics.Typeface.BOLD);
        open.setPadding(24, 24, 32, 24);
        open.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { go(address.getText().toString()); }});
        top.addView(open);
        root.addView(top);
        LinearLayout bar = new LinearLayout(this);
        button(bar, "✕", new Runnable() { public void run() { finish(); }});
        button(bar, "‹", new Runnable() { public void run() { if (web.canGoBack()) web.goBack(); }});
        button(bar, "›", new Runnable() { public void run() { if (web.canGoForward()) web.goForward(); }});
        button(bar, "↻", new Runnable() { public void run() { go(address.getText().toString()); }});
        button(bar, "🖥", new Runnable() { public void run() {
            boolean desktop = !String.valueOf(web.getSettings().getUserAgentString()).contains("X11");
            web.getSettings().setUserAgentString(desktop ? "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Safari/537.36" : null);
            toast(desktop ? "Affichage ordinateur" : "Affichage mobile");
            web.reload();
        }});
        root.addView(bar);
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        root.addView(progress, new LinearLayout.LayoutParams(-1, 10));
        web = new WebView(this);
        web.setBackgroundColor(0xffffffff);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setAllowFileAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String scheme = String.valueOf(r.getUrl().getScheme());
                // redirections des équipements (nom local, autre port, portail) : autorisées
                if (!scheme.equals("http") && !scheme.equals("https")) return true;
                if (r.getUrl().getHost() != null) host = r.getUrl().getHost();
                return false;
            }
            @Override public void onReceivedSslError(WebView v, final SslErrorHandler handler, android.net.http.SslError error) {
                final String h = String.valueOf(Uri.parse(error.getUrl()).getHost());
                if (!h.endsWith(".local") && !h.matches("(10|192\\.168|172\\.(1[6-9]|2\\d|3[01])|100\\.(6[4-9]|[7-9]\\d|1[01]\\d|12[0-7]))\\..*")) {
                    handler.cancel();
                    message("Connexion refusée", "Certificat non valide pour une adresse publique.");
                    return;
                }
                new AlertDialog.Builder(WebFig.this).setTitle("Certificat auto-signé")
                    .setMessage("Continuer vers " + h + " ? Faites-le seulement sur votre propre réseau.").setCancelable(false)
                    .setPositiveButton("Continuer", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { handler.proceed(); }})
                    .setNegativeButton("Annuler", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { handler.cancel(); }}).show();
            }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame()) message("Page inaccessible", r.getUrl() + " : " + e.getDescription());
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int p) {
                progress.setProgress(p);
                progress.setVisibility(p < 100 ? View.VISIBLE : View.INVISIBLE);
            }
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (upload != null) upload.onReceiveValue(null);
                upload = cb;
                try { startActivityForResult(p.createIntent(), UPLOAD); }
                catch (ActivityNotFoundException e) { upload = null; return false; }
                return true;
            }
        });
        web.setDownloadListener(new DownloadListener() {
            public void onDownloadStart(final String url, String agent, String disposition, String type, long size) {
                if (!url.startsWith("http") || !host.equals(Uri.parse(url).getHost())) {
                    toast("Ce téléchargement n'est pas pris en charge ici.");
                    return;
                }
                final String name = URLUtil.guessFileName(url, disposition, type);
                final String cookie = android.webkit.CookieManager.getInstance().getCookie(url);
                new Thread(new Runnable() { public void run() {
                    try {
                        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                        c.setConnectTimeout(8000);
                        c.setReadTimeout(30000);
                        if (cookie != null) c.setRequestProperty("Cookie", cookie);
                        ByteArrayOutputStream out = new ByteArrayOutputStream();
                        try (InputStream in = c.getInputStream()) { Installer.copy(in, out); }
                        download = out.toByteArray();
                        runOnUiThread(new Runnable() { public void run() {
                            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                                    .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE, name), SAVE);
                        }});
                    } catch (IOException e) {
                        runOnUiThread(new Runnable() { public void run() { toast(url.startsWith("https") ? "Téléchargement impossible : en HTTPS auto-signé, utilisez l'adresse http://" : "Téléchargement impossible"); }});
                    }
                }}).start();
            }
        });
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        String direct = getIntent().getStringExtra("url");
        if (direct != null) {
            // « http://ip » venant d'un scan : détecter le bon port
            go(direct.matches("http://[^/:]+/?") ? direct.substring(7).replace("/", "") : direct);
        } else {
            address.setText(getPreferences(0).getString("router", "192.168.88.1"));
            message("Interface du routeur", "Saisissez l'adresse puis touchez « Aller ».");
        }
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        if (code == UPLOAD) {
            if (upload != null) upload.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data));
            upload = null;
        } else if (result == RESULT_OK && data != null && download != null) {
            try (OutputStream out = getContentResolver().openOutputStream(data.getData(), "wt")) {
                out.write(download);
                toast("Fichier enregistré");
            } catch (IOException e) { toast("Échec : " + e.getMessage()); }
            download = null;
        }
    }

    @Override public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }
}
