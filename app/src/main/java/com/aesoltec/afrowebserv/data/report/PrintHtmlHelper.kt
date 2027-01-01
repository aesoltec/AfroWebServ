package com.aesoltec.afrowebserv.data.report

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import java.lang.ref.WeakReference

/**
 * Shared leak-safe helper for rendering static HTML reports to Android [PrintManager] (A4 PDF / printer).
 * Disables JavaScript and file access to keep report rendering strictly sandboxed.
 */
object PrintHtmlHelper {
    private var activeWebViewRef: WeakReference<WebView>? = null

    fun printA4Html(
        context: Context,
        html: String,
        jobName: String
    ) {
        Handler(Looper.getMainLooper()).post {
            val pm = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return@post
            val webView = WebView(context).apply {
                settings.javaScriptEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
            }
            activeWebViewRef = WeakReference(webView)
            webView.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    val target = activeWebViewRef?.get() ?: return
                    val adapter = target.createPrintDocumentAdapter(jobName)
                    val attrs = PrintAttributes.Builder()
                        .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                        .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                        .build()
                    pm.print(jobName, adapter, attrs)
                    activeWebViewRef = null
                }
            }
            webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
        }
    }

    fun escapeHtml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")
}
