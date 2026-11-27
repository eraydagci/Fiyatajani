package com.fiyatajani.app.work

import android.content.Context
import com.fiyatajani.app.data.AppSettings
import com.fiyatajani.app.data.Store
import com.fiyatajani.app.model.PricePoint
import com.fiyatajani.app.model.SearchFilter
import com.fiyatajani.app.model.TrackType
import com.fiyatajani.app.model.TrackedItem
import com.fiyatajani.app.net.Filters
import com.fiyatajani.app.net.PriceParser
import com.fiyatajani.app.net.ProductFetcher
import com.fiyatajani.app.net.SearchEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Bir takip kaydının fiyatını kontrol eder, kaydeder ve gerekirse bildirim gönderir. */
object Checker {

    private data class Found(val price: Double, val store: String, val url: String, val title: String)

    suspend fun check(ctx: Context, item: TrackedItem): TrackedItem = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        try {
            val found = when (item.type) {
                TrackType.URL -> {
                    val p = ProductFetcher.fetch(ctx, item.url)
                    val price = p.price ?: throw Exception("Sayfada fiyat okunamadı")
                    Found(price, p.store, item.url, p.title)
                }
                TrackType.QUERY -> {
                    val sources = AppSettings(ctx).enabledSources()
                    val all = SearchEngine.search(ctx, item.query, sources).flatMap { it.items }
                    val filter = SearchFilter(item.minPrice, item.maxPrice, item.strictMatch, item.excludeWords)
                    val best = Filters.apply(item.query, all, filter).firstOrNull()
                        ?: throw Exception("Filtreye uyan sonuç bulunamadı")
                    Found(best.price, best.source, best.url, best.title)
                }
            }

            // Kontrol sürerken kullanıcı hedefi değiştirmiş olabilir: güncel kaydı al
            val cur = Store.get(item.id) ?: return@withContext item
            val prev = cur.lastPrice
            val updated = cur.copy(
                title = cur.title.ifBlank { found.title },
                lastPrice = found.price,
                lowestPrice = minOf(cur.lowestPrice ?: found.price, found.price),
                lastStore = found.store,
                lastUrl = found.url,
                lastChecked = now,
                lastError = "",
                history = (cur.history + PricePoint(now, found.price)).takeLast(120),
            )
            Store.update(updated)
            maybeNotify(ctx, updated, prev, found)
            updated
        } catch (e: Exception) {
            val cur = Store.get(item.id) ?: return@withContext item
            val u = cur.copy(lastChecked = now, lastError = e.message ?: e.javaClass.simpleName)
            Store.update(u)
            u
        }
    }

    private fun maybeNotify(ctx: Context, item: TrackedItem, prev: Double?, f: Found) {
        val price = f.price
        val name = item.title.ifBlank { item.query }.take(80)
        val target = item.targetPrice
        val notifId = item.id.hashCode()

        if (target != null && price <= target && (prev == null || prev > target || price < prev - 0.009)) {
            Notifier.notify(
                ctx, notifId,
                "🎯 Hedef fiyat: ${PriceParser.format(price)}",
                "$name\n${f.store} • Hedefin: ${PriceParser.format(target)}",
                f.url,
            )
            return
        }
        if (item.notifyOnDrop && prev != null && price < prev - 0.009) {
            val pct = ((prev - price) / prev * 100).toInt()
            Notifier.notify(
                ctx, notifId,
                "📉 Fiyat düştü %$pct: ${PriceParser.format(price)}",
                "$name\n${PriceParser.format(prev)} → ${PriceParser.format(price)} • ${f.store}",
                f.url,
            )
        }
    }
}
