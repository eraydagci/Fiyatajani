package com.fiyatajani.app.net

import android.content.Context
import com.fiyatajani.app.model.SearchFilter
import com.fiyatajani.app.model.SearchResult
import com.fiyatajani.app.model.SourceProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLEncoder
import java.util.Locale

/** Hazır gelen kaynaklar. Ayarlar ekranından açılıp kapatılabilir, yenileri eklenebilir. */
object Sources {
    val builtin = listOf(
        SourceProfile(
            id = "akakce", name = "Akakçe", builtin = true,
            searchUrl = "https://www.akakce.com/arama/?q={q}",
            itemSelector = "#APL > li, ul#APL li",
            titleSelector = "h3, .pn_v8",
            priceSelector = ".pt_v8, [class^=pt_]",
        ),
        SourceProfile(
            id = "cimri", name = "Cimri", builtin = true,
            searchUrl = "https://www.cimri.com/arama?q={q}",
        ),
        SourceProfile(
            id = "trendyol", name = "Trendyol", builtin = true, kind = "trendyol_api",
            searchUrl = "https://apigw.trendyol.com/discovery-web-searchgw-service/v2/api/infinite-scroll/sr?q={q}&culture=tr-TR&pi=1",
        ),
        SourceProfile(
            id = "hepsiburada", name = "Hepsiburada", builtin = true,
            searchUrl = "https://www.hepsiburada.com/ara?q={q}",
        ),
        SourceProfile(
            id = "n11", name = "n11", builtin = true,
            searchUrl = "https://www.n11.com/arama?q={q}",
            itemSelector = "li.column, .columnContent",
            titleSelector = ".productName, h3",
            priceSelector = ".newPrice ins, .newPrice",
        ),
        SourceProfile(
            id = "amazon", name = "Amazon TR", builtin = true,
            searchUrl = "https://www.amazon.com.tr/s?k={q}",
            itemSelector = "div[data-component-type=s-search-result]",
            titleSelector = "h2 span, h2",
            priceSelector = ".a-price .a-offscreen",
            linkSelector = "a[href*=/dp/]",
        ),
        SourceProfile(
            id = "pttavm", name = "PttAVM", builtin = true,
            searchUrl = "https://www.pttavm.com/arama?q={q}",
        ),
        SourceProfile(
            id = "teknosa", name = "Teknosa", builtin = true, enabled = false,
            searchUrl = "https://www.teknosa.com/arama/?s={q}",
        ),
        SourceProfile(
            id = "mediamarkt", name = "MediaMarkt", builtin = true, enabled = false,
            searchUrl = "https://www.mediamarkt.com.tr/tr/search.html?query={q}",
        ),
    )
}

data class SourceResult(val source: SourceProfile, val items: List<SearchResult>, val error: String?)

object SearchEngine {
    private const val MAX_PER_SOURCE = 60

    /** Tüm kaynakları paralel tarar. */
    // Trendyol API çalışmazsa normal arama sayfası bu seçicilerle okunur
    private val trendyolHtml = SourceProfile(
        id = "trendyol_html", name = "Trendyol",
        searchUrl = "https://www.trendyol.com/sr?q={q}",
        itemSelector = ".p-card-wrppr, [class*=p-card-wrppr]",
        titleSelector = ".prdct-desc-cntnr-name, [class*=prdct-desc-cntnr]",
        priceSelector = ".prc-box-dscntd, .price-item, [class*=prc-box]",
    )

    suspend fun search(ctx: Context, query: String, sources: List<SourceProfile>): List<SourceResult> = coroutineScope {
        sources.map { s -> async(Dispatchers.IO) { runSource(ctx, s, query) } }.awaitAll()
    }

    private suspend fun runSource(ctx: Context, s: SourceProfile, query: String): SourceResult = try {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val url = s.searchUrl.replace("{q}", q)
        val items = if (s.kind == "trendyol_api") {
            val api = try {
                parseTrendyol(Http.get(url, json = true), s.name)
            } catch (_: Exception) {
                emptyList()
            }
            api.ifEmpty {
                val u2 = trendyolHtml.searchUrl.replace("{q}", q)
                parseHtml(Fetch.html(ctx, u2), u2, trendyolHtml)
            }
        } else {
            parseHtml(Fetch.html(ctx, url), url, s)
        }
        SourceResult(s, items, null)
    } catch (e: Exception) {
        SourceResult(s, emptyList(), shortError(e))
    }

    private fun shortError(e: Exception): String {
        val m = e.message ?: e.javaClass.simpleName
        return when {
            e is java.net.UnknownHostException || m.contains("resolve host") -> "adres bulunamadı"
            e is java.net.SocketTimeoutException -> "zaman aşımı"
            else -> m.take(60)
        }
    }

    private fun parseTrendyol(body: String, name: String): List<SearchResult> {
        val arr = JSONObject(body).optJSONObject("result")?.optJSONArray("products") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val p = arr.optJSONObject(i) ?: return@mapNotNull null
            val brand = p.optJSONObject("brand")?.optString("name").orEmpty()
            val title = listOf(brand, p.optString("name")).filter { it.isNotBlank() }.joinToString(" ")
            val priceObj = p.optJSONObject("price")
            val price = priceObj?.optDouble("discountedPrice")?.takeIf { !it.isNaN() && it > 0 }
                ?: priceObj?.optDouble("sellingPrice")?.takeIf { !it.isNaN() && it > 0 }
                ?: return@mapNotNull null
            val path = p.optString("url")
            if (path.isBlank()) return@mapNotNull null
            SearchResult(title, price, "https://www.trendyol.com$path", name)
        }.take(MAX_PER_SOURCE)
    }

    fun parseHtml(html: String, baseUrl: String, s: SourceProfile): List<SearchResult> {
        val doc = Jsoup.parse(html, baseUrl)
        bySelectors(doc, s).takeIf { it.isNotEmpty() }?.let { return it }
        byItemList(doc, s.name).takeIf { it.isNotEmpty() }?.let { return it }
        return heuristic(doc, s.name)
    }

    // ---- 1) Kullanıcı / hazır CSS seçicileri
    private fun bySelectors(doc: Document, s: SourceProfile): List<SearchResult> {
        if (s.itemSelector.isBlank()) return emptyList()
        return doc.select(s.itemSelector).mapNotNull { el ->
            val title = (if (s.titleSelector.isNotBlank()) el.selectFirst(s.titleSelector)?.text() else null)
                ?.takeIf { it.isNotBlank() } ?: bestTitle(el) ?: return@mapNotNull null
            val price = (if (s.priceSelector.isNotBlank())
                el.select(s.priceSelector).firstNotNullOfOrNull { PriceParser.findPrice(it.text()) } else null)
                ?: PriceParser.findPrice(el.text()) ?: return@mapNotNull null
            val linkEl = (if (s.linkSelector.isNotBlank()) el.selectFirst(s.linkSelector) else null)
                ?: (if (el.tagName() == "a") el else el.selectFirst("a[href]"))
                ?: return@mapNotNull null
            val href = linkEl.absUrl("href")
            if (!href.startsWith("http")) null else SearchResult(title.trim(), price, href, s.name)
        }.distinctBy { it.url }.take(MAX_PER_SOURCE)
    }

    // ---- 2) JSON-LD ItemList
    private fun byItemList(doc: Document, name: String): List<SearchResult> {
        val out = mutableListOf<SearchResult>()
        for (o in Ld.objects(doc)) {
            if (!Ld.typeIs(o, "ItemList")) continue
            val arr = o.optJSONArray("itemListElement") ?: continue
            for (i in 0 until arr.length()) {
                val e = arr.optJSONObject(i) ?: continue
                val item = e.optJSONObject("item") ?: e
                val title = item.optString("name")
                val url = item.optString("url").ifBlank { e.optString("url") }
                val price = Ld.offerPrice(item.opt("offers")) ?: continue
                if (title.isBlank() || !url.startsWith("http")) continue
                out += SearchResult(title, price, url, name)
            }
        }
        return out.take(MAX_PER_SOURCE)
    }

    // ---- 3) Sezgisel: fiyat içeren küçük öğeleri bul, yukarı çıkıp ürün kartını ve linkini yakala
    private fun heuristic(doc: Document, name: String): List<SearchResult> {
        val body = doc.body() ?: return emptyList()
        val out = LinkedHashMap<String, SearchResult>()
        for (el in body.allElements) {
            if (out.size >= MAX_PER_SOURCE) break
            val t = el.text()
            if (t.length !in 3..32) continue
            val price = PriceParser.findPrice(t) ?: continue

            var card: Element? = el
            var link: Element? = null
            var depth = 0
            while (card != null && depth < 8) {
                if (card.text().length > 900) { card = null; break }
                link = if (card.tagName() == "a" && card.hasAttr("href")) card else card.selectFirst("a[href]")
                if (link != null) break
                card = card.parent(); depth++
            }
            if (card == null || link == null) continue

            var c: Element = card
            var title = bestTitle(c)
            while (title == null && depth < 10) {
                val p = c.parent() ?: break
                if (p.text().length > 900) break
                c = p; depth++
                title = bestTitle(c)
            }
            if (title == null) continue
            val href = link.absUrl("href")
            if (!href.startsWith("http")) continue

            val existing = out[href]
            if (existing == null) {
                out[href] = SearchResult(title, price, href, name)
            } else if (price < existing.price && price >= existing.price * 0.3) {
                // Kartta eski (üstü çizili) + yeni fiyat varsa düşük olanı al
                out[href] = existing.copy(price = price)
            }
        }
        return out.values.toList()
    }

    private fun bestTitle(c: Element): String? {
        fun pick(list: List<String>) = list.map { it.trim() }
            .filter { it.length in 10..250 && PriceParser.findPrice(it) == null }
            .maxByOrNull { it.length }
        return pick(c.select("h1,h2,h3,h4").map { it.text() })
            ?: pick(c.select("a[title]").map { it.attr("title") })
            ?: pick(c.select("img[alt]").map { it.attr("alt") })
            ?: pick(c.select("a").map { it.text() })
    }
}

/** Kural tabanlı filtreleme: kelime eşleşmesi, hariç kelimeler, fiyat aralığı. */
object Filters {
    private val TR = Locale("tr", "TR")

    fun norm(s: String): String = s.lowercase(TR)
        .replace('ç', 'c').replace('ğ', 'g').replace('ı', 'i')
        .replace('ö', 'o').replace('ş', 's').replace('ü', 'u')

    fun tokens(s: String): List<String> =
        norm(s).split(Regex("[^a-z0-9]+")).filter { it.length >= 2 }

    fun apply(query: String, list: List<SearchResult>, f: SearchFilter): List<SearchResult> {
        val qt = tokens(query)
        val ex = tokens(f.exclude)
        return list.filter { r ->
            val tn = norm(r.title)
            val tnNoSpace = tn.replace(" ", "")
            val okMin = f.minPrice?.let { r.price >= it } ?: true
            val okMax = f.maxPrice?.let { r.price <= it } ?: true
            val okWords = !f.strict || qt.all { tn.contains(it) || tnNoSpace.contains(it) }
            val okEx = ex.none { tn.contains(it) }
            okMin && okMax && okWords && okEx
        }.distinctBy { it.url }.sortedBy { it.price }
    }
}
