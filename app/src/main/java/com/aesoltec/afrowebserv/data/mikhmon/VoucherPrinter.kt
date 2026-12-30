package com.aesoltec.afrowebserv.data.mikhmon

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import com.aesoltec.afrowebserv.data.routeros.HotspotUser
import java.lang.ref.WeakReference

enum class VoucherTemplate(val label: String, val columns: Int, val isThermal: Boolean) {
    A4_STANDARD("Grille A4 Standard (3 col.)", 3, false),
    A4_COMPACT("Grille A4 Compacte (4 col.)", 4, false),
    THERMAL_58MM("Imprimante Thermique (58/80mm)", 1, true)
}

object VoucherPrinter {
    private var activePrintWebView: WeakReference<WebView>? = null

    fun buildTicketsHtml(
        users: List<HotspotUser>,
        siteName: String,
        dnsName: String,
        priceLabel: String,
        template: VoucherTemplate
    ): String {
        val cardsHtml = users.take(100).mapIndexed { idx, u ->
            """
            <div class="ticket">
                <div class="t-header">
                    <span class="t-brand">${escapeHtml(siteName)}</span>
                    <span class="t-num">#${idx + 1}</span>
                </div>
                <div class="t-code-box">
                    <div class="t-code-lbl">CODE TICKET</div>
                    <div class="t-code">${escapeHtml(u.name)}</div>
                </div>
                <div class="t-meta">
                    <span>⏱ ${escapeHtml(u.uptimeLimit.ifEmpty { "Illimité" })}</span>
                    ${if (priceLabel.isNotEmpty()) "<span class=\"t-price\">${escapeHtml(priceLabel)}</span>" else ""}
                </div>
                <div class="t-footer">Wi-Fi · http://${escapeHtml(dnsName)}</div>
            </div>
            """.trimIndent()
        }.joinToString("\n")

        val layoutCss = if (template.isThermal) {
            """
            body { font-family: sans-serif; margin: 0; padding: 4px; width: 220px; }
            .grid { display: flex; flex-direction: column; gap: 10px; }
            .ticket { border: 1.5px dashed #111; padding: 8px; border-radius: 6px; page-break-inside: avoid; }
            """
        } else {
            """
            body { font-family: sans-serif; margin: 0; padding: 12px; background: #fff; }
            .grid { display: grid; grid-template-columns: repeat(${template.columns}, 1fr); gap: 10px; }
            .ticket { border: 1.5px dashed #0B6E4F; border-radius: 10px; padding: 10px; page-break-inside: avoid; background: #fcfefd; }
            """
        }

        return """
            <!DOCTYPE html>
            <html lang="fr">
            <head>
                <meta charset="utf-8">
                <style>
                    * { box-sizing: border-box; }
                    $layoutCss
                    .t-header { display: flex; justify-content: space-between; align-items: center; border-bottom: 1px solid #dfe9e4; padding-bottom: 4px; margin-bottom: 6px; }
                    .t-brand { font-size: 11px; font-weight: 800; color: #0B6E4F; text-transform: uppercase; }
                    .t-num { font-size: 10px; color: #5b6f66; font-family: monospace; }
                    .t-code-box { background: #f3f7f5; border-radius: 6px; padding: 6px 4px; text-align: center; margin: 4px 0; }
                    .t-code-lbl { font-size: 8px; letter-spacing: 0.8px; color: #5b6f66; font-weight: 700; }
                    .t-code { font-size: 17px; font-weight: 900; color: #143025; font-family: monospace; letter-spacing: 1.2px; margin-top: 2px; }
                    .t-meta { display: flex; justify-content: space-between; align-items: center; font-size: 11px; color: #143025; margin-top: 6px; font-weight: 600; }
                    .t-price { background: #F2A900; color: #fff; padding: 2px 6px; border-radius: 4px; font-size: 10px; font-weight: 800; }
                    .t-footer { font-size: 9px; color: #5b6f66; text-align: center; margin-top: 6px; }
                </style>
            </head>
            <body>
                <div class="grid">$cardsHtml</div>
            </body>
            </html>
        """.trimIndent()
    }

    fun printTickets(
        context: Context,
        users: List<HotspotUser>,
        siteName: String,
        dnsName: String,
        priceLabel: String,
        template: VoucherTemplate
    ) {
        val html = buildTicketsHtml(users, siteName, dnsName, priceLabel, template)
        val mainHandler = Handler(Looper.getMainLooper())
        mainHandler.post {
            val pm = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return@post
            val webView = WebView(context)
            activePrintWebView?.get()?.let { old ->
                runCatching {
                    old.stopLoading()
                    old.destroy()
                }
            }
            activePrintWebView = WeakReference(webView)
            webView.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    val target = activePrintWebView?.get() ?: return
                    val jobName = "Tickets_${siteName.replace(" ", "_")}"
                    val adapter = target.createPrintDocumentAdapter(jobName)
                    val attrs = PrintAttributes.Builder()
                        .setMediaSize(
                            if (template.isThermal) PrintAttributes.MediaSize.NA_INDEX_3X5
                            else PrintAttributes.MediaSize.ISO_A4
                        )
                        .build()
                    pm.print(jobName, adapter, attrs)
                    mainHandler.postDelayed({
                        if (activePrintWebView?.get() === target) {
                            activePrintWebView = null
                        }
                        runCatching { target.destroy() }
                    }, 30_000L)
                }
            }
            webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
        }
    }

    private fun escapeHtml(s: String): String {
        return s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
    }
}
