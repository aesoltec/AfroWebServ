package com.aesoltec.afrowebserv.ui.browser

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.print.PrintManager
import android.text.TextUtils
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.aesoltec.afrowebserv.data.network.NetsUtil
import com.aesoltec.afrowebserv.data.server.LocalMikhmonServer
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroGoldSecondary
import com.aesoltec.afrowebserv.ui.theme.AfroGreenDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenLight
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebFigScreen(
    initialUrl: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var urlText by remember { mutableStateOf(initialUrl) }
    var resolvedTargetUrl by remember { mutableStateOf<String?>(null) }
    var webViewInstance by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var isDesktopMode by remember { mutableStateOf(false) }
    var sslDialogState by remember { mutableStateOf<Pair<SslErrorHandler, String>?>(null) }

    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    val fileChooserLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        pendingFileCallback?.onReceiveValue(if (uris.isEmpty()) null else uris.toTypedArray())
        pendingFileCallback = null
    }

    var pendingSaveContent by remember { mutableStateOf<String?>(null) }
    val saveDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val content = pendingSaveContent
        pendingSaveContent = null
        if (uri != null && content != null) {
            try {
                context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, "Fichier exporté", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Échec : ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    LaunchedEffect(initialUrl) {
        val target = resolveBestWebUrl(context, initialUrl)
        urlText = target
        resolvedTargetUrl = target
    }

    val navigateBackOrClose: () -> Unit = {
        if (webViewInstance?.canGoBack() == true) {
            webViewInstance?.goBack()
        } else {
            onClose()
        }
    }

    BackHandler(onBack = navigateBackOrClose)

    val isLocalMikhmon = remember(initialUrl, urlText) {
        val u = urlText.ifBlank { initialUrl }
        u.contains("127.0.0.1") || u.contains("localhost", ignoreCase = true)
    }
    var showUrlBar by remember(initialUrl) { mutableStateOf(!isLocalMikhmon) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White)
            .testTag("webfig_screen")
    ) {
        if (isLocalMikhmon && !showUrlBar) {
            // Sleek Image-1 Top Action Bar: Accueil | Actualiser | Imprimer
            Surface(
                color = AfroBackground,
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = navigateBackOrClose,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color.White,
                            contentColor = AfroGreenPrimary
                        ),
                        border = BorderStroke(1.dp, Color(0xFFE0E8E3)),
                        contentPadding = PaddingValues(horizontal = 6.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_webfig_close")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Retour", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { webViewInstance?.reload() },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color.White,
                            contentColor = AfroGreenPrimary
                        ),
                        border = BorderStroke(1.dp, Color(0xFFE0E8E3)),
                        contentPadding = PaddingValues(horizontal = 6.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Actualiser", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                            webViewInstance?.let { web ->
                                val adapter = web.createPrintDocumentAdapter("Mikhmon_Tickets")
                                printManager?.print("Mikhmon_Tickets", adapter, null)
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color.White,
                            contentColor = AfroGreenPrimary
                        ),
                        border = BorderStroke(1.dp, Color(0xFFE0E8E3)),
                        contentPadding = PaddingValues(horizontal = 6.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Imprimer", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    IconButton(onClick = { showUrlBar = true }) {
                        Icon(Icons.Default.Language, contentDescription = "Afficher URL", tint = AfroGreenPrimary)
                    }
                }
            }
        } else {
            // Top Toolbar with readable white URL field
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AfroGreenPrimary)
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("btn_webfig_close")) {
                        Icon(Icons.Default.Close, contentDescription = "Fermer", tint = Color.White)
                    }

                    OutlinedTextField(
                        value = urlText,
                        onValueChange = { urlText = it },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        textStyle = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 13.sp,
                            color = AfroTextInk
                        ),
                        placeholder = { Text("http://ip-du-routeur", fontSize = 13.sp, color = AfroTextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White,
                            focusedTextColor = AfroTextInk,
                            unfocusedTextColor = AfroTextInk,
                            focusedBorderColor = AfroGoldSecondary,
                            unfocusedBorderColor = Color.Transparent,
                            cursorColor = AfroGreenPrimary
                        ),
                        modifier = Modifier.weight(1f).testTag("input_webfig_url")
                    )

                    Spacer(modifier = Modifier.width(6.dp))

                    Button(
                        onClick = {
                            scope.launch {
                                val target = resolveBestWebUrl(context, urlText)
                                urlText = target
                                webViewInstance?.loadUrl(target)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenDark),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_webfig_go")
                    ) {
                        Text("Aller", color = Color.White)
                    }
                }
            }

            // Secondary navigation row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AfroGreenDark)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { if (webViewInstance?.canGoBack() == true) webViewInstance?.goBack() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Précédent", tint = Color.White)
                }
                IconButton(onClick = { if (webViewInstance?.canGoForward() == true) webViewInstance?.goForward() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Suivant", tint = Color.White)
                }
                IconButton(onClick = { webViewInstance?.reload() }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Actualiser", tint = Color.White)
                }
                IconButton(onClick = {
                    isDesktopMode = !isDesktopMode
                    webViewInstance?.settings?.userAgentString = if (isDesktopMode) {
                        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126 Safari/537.36"
                    } else null
                    webViewInstance?.reload()
                }) {
                    Icon(
                        Icons.Default.DesktopWindows,
                        contentDescription = "Mode Bureau",
                        tint = if (isDesktopMode) AfroGoldSecondary else Color.White
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                if (isLocalMikhmon) {
                    TextButton(onClick = { showUrlBar = false }) {
                        Text("Barre simple", color = Color.White, fontSize = 12.sp)
                    }
                }
                IconButton(onClick = {
                    val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                    webViewInstance?.let { web ->
                        val adapter = web.createPrintDocumentAdapter("AfroWebServ_Page")
                        printManager?.print("AfroWebServ_Page", adapter, null)
                    }
                }) {
                    Icon(Icons.Default.Print, contentDescription = "Imprimer", tint = Color.White)
                }
            }
        }

        if (progress in 0.01f..0.99f) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(4.dp),
                color = AfroGreenLight
            )
        }

        val showPublicHttpWarning = remember(urlText) {
            isInsecurePublicHttpUrl(urlText)
        }
        if (showPublicHttpWarning) {
            Surface(
                color = Color(0xFFFFF3E0),
                border = BorderStroke(1.dp, Color(0xFFE65100).copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth().testTag("webfig_http_warning_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Default.Warning,
                        contentDescription = "Connexion non chiffrée",
                        tint = Color(0xFFE65100),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Connexion HTTP en clair vers un hôte public : vos identifiants peuvent être interceptés. Préférez HTTPS.",
                        fontSize = 11.sp,
                        color = Color(0xFFBF360C),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        val readyUrl = resolvedTargetUrl
        if (readyUrl != null) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            databaseEnabled = true
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            builtInZoomControls = true
                            displayZoomControls = false
                            allowFileAccess = false
                            cacheMode = if (isLocalMikhmon) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
                            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        }
                        val webViewRef = this
                        CookieManager.getInstance().apply {
                            setAcceptCookie(true)
                            setAcceptThirdPartyCookies(webViewRef, false)
                        }
                        if (isLocalMikhmon) {
                            clearCache(false)
                        }

                        val mainHandler = Handler(Looper.getMainLooper())
                        var localhostRetries = 0
                        val lastLoadedHost = java.util.concurrent.atomic.AtomicReference<String?>(
                            runCatching { Uri.parse(readyUrl).host }.getOrNull()
                        )

                        // JavascriptInterface executes on JavaBridge background thread -> expose ONLY on local AfroWebServ/Mikhmon origin
                        if (isLocalMikhmon) {
                            addJavascriptInterface(object {
                                @JavascriptInterface
                                fun save(name: String, content: String) {
                                    mainHandler.post {
                                        val currentHost = webViewRef.url?.let { runCatching { Uri.parse(it).host }.getOrNull() }
                                        if (currentHost != "127.0.0.1" && currentHost != "localhost") return@post
                                        pendingSaveContent = content
                                        val safeName = name.ifBlank { "export.json" }
                                        try {
                                            saveDocumentLauncher.launch(safeName)
                                        } catch (_: Exception) {
                                            pendingSaveContent = null
                                            Toast.makeText(ctx, "Aucune application disponible pour enregistrer ce fichier.", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                }

                                @JavascriptInterface
                                fun networks(): String {
                                    val host = lastLoadedHost.get()
                                    if (host != "127.0.0.1" && host != "localhost") return "[]"
                                    return NetsUtil.getNetworksJson()
                                }

                                @JavascriptInterface
                                fun print() {
                                    mainHandler.post {
                                        val currentHost = webViewRef.url?.let { runCatching { Uri.parse(it).host }.getOrNull() }
                                        if (currentHost != "127.0.0.1" && currentHost != "localhost") return@post
                                        val pm = ctx.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                                        val adapter = createPrintDocumentAdapter("Tickets")
                                        pm?.print("Tickets", adapter, null)
                                    }
                                }
                            }, "Afro")
                        }

                        setDownloadListener { url, _, _, _, _ ->
                            try {
                                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            } catch (_: ActivityNotFoundException) {
                                Toast.makeText(ctx, "Aucune application trouvée pour ce téléchargement.", Toast.LENGTH_SHORT).show()
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val uri = request?.url ?: return false
                                if (uri.scheme == "http" || uri.scheme == "https") {
                                    urlText = uri.toString()
                                    if (request.isForMainFrame) {
                                        lastLoadedHost.set(uri.host)
                                    }
                                    return false
                                }
                                try {
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                } catch (_: Exception) { }
                                return true
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                super.onPageStarted(view, url, favicon)
                                if (!url.isNullOrBlank()) {
                                    lastLoadedHost.set(runCatching { Uri.parse(url).host }.getOrNull())
                                }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                CookieManager.getInstance().flush()
                                if (!url.isNullOrBlank()) {
                                    urlText = url
                                    lastLoadedHost.set(runCatching { Uri.parse(url).host }.getOrNull())
                                }
                            }

                            override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                                val host = error?.url?.let { Uri.parse(it).host } ?: ""
                                if (isPrivateOrLocalHost(host)) {
                                    handler?.proceed()
                                } else if (handler != null) {
                                    sslDialogState = Pair(handler, host)
                                }
                            }

                            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                                if (request?.isForMainFrame == true) {
                                    val reqUrl = request.url?.toString() ?: ""
                                    val host = request.url?.host ?: ""
                                    if ((host == "127.0.0.1" || host == "localhost") && localhostRetries++ < 6) {
                                        if (!LocalMikhmonServer.status.value.isRunning) {
                                            LocalMikhmonServer.start(ctx.applicationContext)
                                        }
                                        mainHandler.postDelayed({
                                            view?.loadUrl(reqUrl)
                                        }, 700)
                                        return
                                    }

                                    // Automatic fallback: If http:// failed on private host (port 80 closed), auto-try https://
                                    if (reqUrl.startsWith("http://") && !reqUrl.startsWith("http://127.0.0.1") && isPrivateOrLocalHost(host)) {
                                        val httpsFallback = "https://" + reqUrl.removePrefix("http://")
                                        mainHandler.post {
                                            urlText = httpsFallback
                                            view?.loadUrl(httpsFallback)
                                        }
                                        return
                                    }

                                    val safeReqUrl = TextUtils.htmlEncode(reqUrl)
                                    val baseHost = TextUtils.htmlEncode(host.ifEmpty { "routeur" })
                                    val errorHtml = """
                                        <!doctype html>
                                        <html lang="fr">
                                        <head>
                                          <meta charset="utf-8">
                                          <meta name="viewport" content="width=device-width, initial-scale=1">
                                          <style>
                                            body { font-family: -apple-system, system-ui, sans-serif; padding: 20px; background: #f4f8f6; color: #143025; }
                                            .card { background: #fff; border-radius: 18px; padding: 22px; box-shadow: 0 4px 15px rgba(0,0,0,0.06); border: 1px solid #dbe6e0; max-width: 500px; margin: auto; }
                                            h2 { color: #0B6E4F; margin-top: 0; font-size: 20px; }
                                            p { line-height: 1.5; font-size: 14px; }
                                            .btn { display: inline-block; padding: 10px 14px; margin: 6px 4px 6px 0; background: #0B6E4F; color: #fff; text-decoration: none; border-radius: 10px; font-weight: bold; font-size: 13px; }
                                            .btn-alt { background: #3c8dbc; }
                                            .btn-gold { background: #F2A900; color: #16352a; }
                                            code { background: #e8f0ec; padding: 3px 6px; border-radius: 6px; font-family: monospace; font-size: 13px; }
                                            .hint { font-size: 12px; color: #5b6f66; margin-top: 14px; border-top: 1px solid #e2ede7; padding-top: 10px; }
                                          </style>
                                        </head>
                                        <body>
                                          <div class="card">
                                            <h2>Équipement non joignable</h2>
                                            <p>Impossible d'établir la connexion web avec <code>$safeReqUrl</code>.</p>
                                            <p>Essayez les ports et protocoles habituels des équipements MikroTik & antennes :</p>
                                            <div>
                                              <a class="btn" href="http://$baseHost/">HTTP (Port 80)</a>
                                              <a class="btn" href="https://$baseHost/">HTTPS (Port 443 / SSL)</a>
                                              <a class="btn btn-alt" href="http://$baseHost:8080/">Port 8080</a>
                                              <a class="btn btn-alt" href="https://$baseHost:8443/">Port 8443 (SSL)</a>
                                              <a class="btn btn-gold" href="http://$baseHost/webfig/">WebFig direct</a>
                                            </div>
                                            <div class="hint">
                                              Vérifiez que votre téléphone est bien connecté au Wi-Fi du routeur et que l'IP <b>$baseHost</b> est dans votre sous-réseau.
                                            </div>
                                          </div>
                                        </body>
                                        </html>
                                    """.trimIndent()
                                    view?.loadDataWithBaseURL(null, errorHtml, "text/html", "UTF-8", null)
                                }
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress / 100f
                                if (newProgress == 100 && isLocalMikhmon) {
                                    val host = view?.url?.let { runCatching { Uri.parse(it).host }.getOrNull() }
                                    if (host == "127.0.0.1" || host == "localhost") {
                                        view.evaluateJavascript("if(window.Afro){window.print=function(){Afro.print();};}", null)
                                    }
                                }
                            }

                            override fun onShowFileChooser(
                                webView: WebView?,
                                filePathCallback: ValueCallback<Array<Uri>>?,
                                fileChooserParams: FileChooserParams?
                            ): Boolean {
                                pendingFileCallback?.onReceiveValue(null)
                                pendingFileCallback = filePathCallback
                                return try {
                                    fileChooserLauncher.launch(arrayOf("*/*"))
                                    true
                                } catch (_: Exception) {
                                    pendingFileCallback = null
                                    false
                                }
                            }
                        }

                        loadUrl(readyUrl)
                        webViewInstance = this
                    }
                },
                update = { webView ->
                    if (readyUrl != webView.url && urlText == readyUrl) {
                        webView.loadUrl(readyUrl)
                    }
                },
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        }
    }

    sslDialogState?.let { (handler, host) ->
        AlertDialog(
            onDismissRequest = {
                handler.cancel()
                sslDialogState = null
            },
            title = { Text("Certificat auto-signé", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "L'équipement $host utilise un certificat HTTPS auto-signé (habituel sur RouterOS et antennes locales). Continuer ?",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(onClick = {
                    handler.proceed()
                    sslDialogState = null
                }) {
                    Text("Continuer")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    handler.cancel()
                    sslDialogState = null
                }) {
                    Text("Annuler")
                }
            }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            pendingFileCallback?.onReceiveValue(null)
            webViewInstance?.destroy()
        }
    }
}

private fun isPrivateOrLocalHost(host: String): Boolean {
    if (host.isBlank()) return false
    val h = host.lowercase(java.util.Locale.ROOT).trim()
    if (h == "127.0.0.1" || h == "localhost" || h.endsWith(".local")) return true
    if (h.startsWith("192.168.") || h.startsWith("10.") || h.startsWith("169.254.")) return true
    if (h.startsWith("172.")) {
        val second = h.substringAfter("172.").substringBefore(".").toIntOrNull()
        if (second != null && second in 16..31) return true
    }
    return false
}

private fun isInsecurePublicHttpUrl(rawUrl: String): Boolean {
    val trimmed = rawUrl.trim()
    if (!trimmed.startsWith("http://", ignoreCase = true)) return false
    val host = trimmed.removePrefix("http://").removePrefix("HTTP://")
        .substringBefore("/")
        .substringBefore("?")
        .substringBefore(":")
    return host.isNotBlank() && !isPrivateOrLocalHost(host)
}

private suspend fun resolveBestWebUrl(context: Context, raw: String): String = withContext(Dispatchers.IO) {
    val trimmed = raw.trim().ifEmpty {
        com.aesoltec.afrowebserv.data.network.NetsUtil.getSuggestedRouterIp()
            ?: LocalMikhmonServer.status.value.baseUrl
    }
    val withoutScheme = trimmed.removePrefix("http://").removePrefix("https://")
    val hostPortPart = withoutScheme.substringBefore("/")
    val pathSuffix = if (withoutScheme.contains("/")) "/" + withoutScheme.substringAfter("/") else ""
    val hostOnly = hostPortPart.substringBefore(":")
    val explicitPort = if (hostPortPart.contains(":")) hostPortPart.substringAfter(":").toIntOrNull() else null

    val isLocalHost = hostOnly == "127.0.0.1" || hostOnly.equals("localhost", ignoreCase = true)
    if (isLocalHost) {
        if (!LocalMikhmonServer.status.value.isRunning) {
            LocalMikhmonServer.start(context.applicationContext)
            for (i in 0 until 60) {
                if (LocalMikhmonServer.status.value.isRunning) break
                delay(100)
            }
        }
        val activeBase = LocalMikhmonServer.status.value.baseUrl
        return@withContext "$activeBase$pathSuffix"
    }

    if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
        return@withContext trimmed
    }

    val candidates = if (explicitPort != null) {
        listOf(explicitPort to "http://$hostOnly:$explicitPort$pathSuffix")
    } else {
        listOf(
            80 to "http://$hostOnly$pathSuffix",
            443 to "https://$hostOnly$pathSuffix",
            8080 to "http://$hostOnly:8080$pathSuffix",
            8443 to "https://$hostOnly:8443$pathSuffix"
        )
    }

    for ((port, url) in candidates) {
        try {
            Socket().use { s ->
                s.connect(InetSocketAddress(hostOnly, port), 600)
                return@withContext url
            }
        } catch (_: Exception) { }
    }
    "http://$trimmed"
}
