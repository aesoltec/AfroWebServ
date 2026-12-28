package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.net.http.SslError
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.JavascriptInterface
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.components.AfroTopBar
import com.example.ui.theme.RoseStatus

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebBrowserScreen(
    initialUrl: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var urlInput by remember(initialUrl) { mutableStateOf(initialUrl) }
    var activeUrl by remember(initialUrl) { mutableStateOf(normalizeUrl(initialUrl)) }
    var progress by remember { mutableIntStateOf(0) }
    var desktopMode by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var pendingSslHandler by remember { mutableStateOf<SslErrorHandler?>(null) }
    var pendingSslHost by remember { mutableStateOf("") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun triggerPrint(jobName: String = "Mikhmon") {
        val view = webViewRef
        if (view == null) {
            Toast.makeText(context, "Page non prête pour l’impression.", Toast.LENGTH_SHORT).show()
            return
        }
        val pm = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
        if (pm == null) {
            Toast.makeText(context, "Service d’impression Android indisponible.", Toast.LENGTH_LONG).show()
            return
        }
        runCatching {
            val safeTitle = view.title?.takeIf { it.isNotBlank() }?.take(48) ?: jobName
            val attrs = PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .build()
            pm.print(safeTitle, view.createPrintDocumentAdapter(safeTitle), attrs)
        }.onFailure { err ->
            Toast.makeText(context, "Erreur impression : ${err.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        AfroTopBar(
            title = "Navigateur / Mikhmon",
            subtitle = if (desktopMode) "Mode Bureau actif" else "Mode Mobile • Impression A4",
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = {
                        desktopMode = !desktopMode
                        webViewRef?.settings?.userAgentString = if (desktopMode) {
                            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/124.0.0.0 Safari/537.36"
                        } else null
                        webViewRef?.reload()
                    },
                    modifier = Modifier.testTag("browser_desktop_toggle"),
                ) {
                    Icon(
                        if (desktopMode) Icons.Rounded.Smartphone else Icons.Rounded.DesktopWindows,
                        contentDescription = "Basculer mode bureau",
                    )
                }
            },
        )

        // Barre d'actions principale fidèle à la capture : Accueil | Actualiser | Imprimer
        Surface(color = MaterialTheme.colorScheme.background) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onBack,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("browser_home_button"),
                ) {
                    Icon(Icons.Rounded.Home, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Accueil", maxLines = 1, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = {
                        errorMessage = null
                        webViewRef?.reload()
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("browser_refresh_button"),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Actualiser", maxLines = 1, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = { triggerPrint("Mikhmon") },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("browser_print_button"),
                ) {
                    Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Imprimer", maxLines = 1, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Barre d'adresse compacte
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                IconButton(onClick = { if (webViewRef?.canGoBack() == true) webViewRef?.goBack() }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Page précédente")
                }
                IconButton(onClick = { if (webViewRef?.canGoForward() == true) webViewRef?.goForward() }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Page suivante")
                }
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    placeholder = { Text("http://192.168.88.1") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        errorMessage = null
                        activeUrl = normalizeUrl(urlInput)
                        webViewRef?.loadUrl(activeUrl)
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("browser_go_button"),
                ) {
                    Text("Aller")
                }
            }
        }
        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        settings.allowFileAccess = false
                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun print() {
                                    post { triggerPrint("Tickets") }
                                }
                            },
                            "Afro",
                        )
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress
                                if (newProgress == 100) {
                                    view?.evaluateJavascript(
                                        "window.print=function(){if(window.Afro&&window.Afro.print){window.Afro.print();}};",
                                        null,
                                    )
                                }
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val next = request?.url?.toString() ?: return false
                                urlInput = next
                                return false
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (!url.isNullOrBlank()) urlInput = url
                                view?.evaluateJavascript(
                                    "window.print=function(){if(window.Afro&&window.Afro.print){window.Afro.print();}};",
                                    null,
                                )
                            }

                            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                                if (request?.isForMainFrame == true) {
                                    errorMessage = "Impossible d’afficher ${request.url} : ${error?.description ?: "aucune interface web détectée sur ce port (80/443)."}."
                                }
                            }

                            override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                                pendingSslHost = error?.url ?: activeUrl
                                pendingSslHandler = handler
                            }
                        }
                        webViewRef = this
                        loadUrl(activeUrl)
                    }
                },
            )

            if (errorMessage != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(Icons.Rounded.ErrorOutline, null, tint = RoseStatus, modifier = Modifier.padding(bottom = 12.dp))
                        Text("Page web inaccessible", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(8.dp))
                        Text(errorMessage.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = {
                                val alt = if (activeUrl.startsWith("https://")) activeUrl.replace("https://", "http://")
                                else activeUrl.replace("http://", "https://")
                                errorMessage = null
                                urlInput = alt
                                activeUrl = alt
                                webViewRef?.loadUrl(alt)
                            }) { Text("Essayer HTTP/HTTPS") }
                            Button(onClick = {
                                errorMessage = null
                                webViewRef?.reload()
                            }) { Text("Réessayer") }
                        }
                    }
                }
            }
        }
    }

    pendingSslHandler?.let { handler ->
        AlertDialog(
            onDismissRequest = {
                handler.cancel()
                pendingSslHandler = null
            },
            title = { Text("Certificat HTTPS non vérifié") },
            text = {
                Text("L’équipement ($pendingSslHost) utilise un certificat auto-signé (fréquent sur Ubiquiti airMAX / Grandstream en local). Voulez-vous continuer uniquement si vous êtes sur votre réseau privé ?")
            },
            dismissButton = {
                TextButton(onClick = {
                    handler.cancel()
                    pendingSslHandler = null
                }) { Text("Annuler") }
            },
            confirmButton = {
                Button(onClick = {
                    handler.proceed()
                    pendingSslHandler = null
                }) { Text("Continuer") }
            },
        )
    }
}

private fun normalizeUrl(raw: String): String {
    val t = raw.trim()
    if (t.isEmpty()) return "http://127.0.0.1:8080"
    return if (t.startsWith("http://") || t.startsWith("https://")) t else "http://$t"
}
