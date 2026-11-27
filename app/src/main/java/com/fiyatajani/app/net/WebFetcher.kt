package com.fiyatajani.app.net

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONTokener
import java.io.IOException
import kotlin.coroutines.resume

/**
 * Bot korumalı siteler (403) için: sayfayı görünmez bir WebView'de (telefondaki gerçek Chrome motoru)
 * açar, JavaScript/çerez doğrulamasının bitmesini bekler ve oluşan HTML'i döndürür.
 */
object WebFetcher {
    private val sem = Semaphore(2)

    private val blockMarkers = listOf(
        "Just a moment", "cf-chl", "Checking your browser", "Access Denied",
        "px-captcha", "Attention Required", "Erişim engellendi",
    )

    fun looksBlocked(html: String): Boolean = blockMarkers.any { html.contains(it, ignoreCase = true) }

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun fetch(ctx: Context, url: String, timeoutMs: Long = 25_000): String = sem.withPermit {
        withContext(Dispatchers.Main) {
            val wv = WebView(ctx.applicationContext)
            try {
                wv.settings.javaScriptEnabled = true
                wv.settings.domStorageEnabled = true
                wv.settings.loadsImagesAutomatically = false
                wv.settings.blockNetworkImage = true
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)

                var finished = false
                wv.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, u: String?) {
                        finished = true
                    }
                }
                wv.loadUrl(url, mapOf("Accept-Language" to "tr-TR,tr;q=0.9"))

                val start = System.currentTimeMillis()
                var html = ""
                while (System.currentTimeMillis() - start < timeoutMs) {
                    delay(1500)
                    if (!finished) continue
                    html = evalHtml(wv)
                    if (html.length > 5000 && !looksBlocked(html)) {
                        delay(1200) // JS ile sonradan gelen ürünler için kısa bekleme
                        return@withContext evalHtml(wv).ifBlank { html }
                    }
                }
                when {
                    html.isBlank() -> throw IOException("Sayfa yüklenemedi (zaman aşımı)")
                    looksBlocked(html) -> throw IOException("Bot koruması geçilemedi")
                    else -> html
                }
            } finally {
                wv.stopLoading()
                wv.destroy()
            }
        }
    }

    private suspend fun evalHtml(wv: WebView): String = suspendCancellableCoroutine { cont ->
        wv.evaluateJavascript("document.documentElement.outerHTML") { r ->
            val s = try {
                JSONTokener(r).nextValue() as? String ?: ""
            } catch (_: Exception) {
                ""
            }
            if (cont.isActive) cont.resume(s)
        }
    }
}

/** Önce hızlı HTTP isteği; engellenirse (403/429 veya koruma sayfası) WebView ile dener. */
object Fetch {
    suspend fun html(ctx: Context, url: String): String {
        val fast = try {
            withContext(Dispatchers.IO) { Http.get(url) }
        } catch (e: BlockedException) {
            null
        }
        if (fast != null && !WebFetcher.looksBlocked(fast)) return fast
        return WebFetcher.fetch(ctx, url)
    }
}
