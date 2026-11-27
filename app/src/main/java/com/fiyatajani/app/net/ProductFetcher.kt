package com.fiyatajani.app.net

import android.content.Context
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Document

data class ProductInfo(val title: String, val price: Double?, val store: String)

/** Herhangi bir ürün sayfası linkinden başlık ve güncel fiyatı okur. */
object ProductFetcher {

    // Sırayla denenen bilinen fiyat seçicileri (yurt içi siteler) + genel yedekler
    private val cssCandidates = listOf(
        ".prc-dsc", ".product-price-container .prc-dsc",            // Trendyol
        "[data-test-id=price-current-price]", "#offering-price",     // Hepsiburada
        "#corePrice_feature_div .a-offscreen", ".a-price .a-offscreen", // Amazon
        ".newPrice ins", ".newPrice",                                // n11
        ".pt_v8", ".pb_v8 .pt_v8",                                   // Akakçe
        ".product-list__price", ".product-price", ".price-new", ".current-price",
        "[class*=price]", "[class*=Price]", "[class*=fiyat]",
    )

    private val scriptRe =
        Regex(""""(?:sellingPrice|discountedPrice|salePrice|finalPrice|price)"\s*:\s*"?(\d+(?:[.,]\d+)?)""")

    suspend fun fetch(ctx: Context, url: String): ProductInfo {
        val html = Fetch.html(ctx, url)
        val doc = Jsoup.parse(html, url)
        val store = url.toHttpUrlOrNull()?.host?.removePrefix("www.") ?: ""
        val title = doc.selectFirst("meta[property=og:title]")?.attr("content")?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("h1")?.text()?.takeIf { it.isNotBlank() }
            ?: doc.title()
        return ProductInfo(title.trim(), extractPrice(doc, html), store)
    }

    fun extractPrice(doc: Document, html: String): Double? {
        // 1) JSON-LD Product
        for (o in Ld.objects(doc)) {
            if (Ld.typeIs(o, "Product")) Ld.offerPrice(o.opt("offers"))?.let { return it }
        }
        // 2) Meta etiketleri
        val metas = listOf(
            "meta[property=product:price:amount]",
            "meta[property=og:price:amount]",
            "meta[itemprop=price]",
            "[itemprop=price][content]",
        )
        for (sel in metas) {
            val v = doc.selectFirst(sel)?.attr("content")?.let { PriceParser.parseNumber(it) }
            if (v != null && v > 0) return v
        }
        // 3) CSS seçicileri
        for (sel in cssCandidates) {
            for (el in doc.select(sel).take(25)) {
                val t = el.text()
                if (t.length > 60) continue
                PriceParser.findPrice(t)?.let { return it }
            }
        }
        // 4) Gömülü script verisi (son çare)
        scriptRe.find(html)?.groupValues?.get(1)?.let { PriceParser.parseNumber(it) }
            ?.takeIf { it > 0 }?.let { return it }
        return null
    }
}
