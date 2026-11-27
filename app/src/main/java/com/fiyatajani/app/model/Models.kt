package com.fiyatajani.app.model

import org.json.JSONArray
import org.json.JSONObject

enum class TrackType { URL, QUERY }

data class PricePoint(val time: Long, val price: Double)

/** Takip edilen bir ürün linki veya bir arama. */
data class TrackedItem(
    val id: String,
    val type: TrackType,
    val title: String,
    val url: String = "",
    val query: String = "",
    val targetPrice: Double? = null,
    val notifyOnDrop: Boolean = true,
    // Arama takibi için filtreler
    val minPrice: Double? = null,
    val maxPrice: Double? = null,
    val strictMatch: Boolean = true,
    val excludeWords: String = "",
    // Son durum
    val lastPrice: Double? = null,
    val lowestPrice: Double? = null,
    val lastStore: String = "",
    val lastUrl: String = "",
    val lastChecked: Long = 0,
    val lastError: String = "",
    val history: List<PricePoint> = emptyList(),
    val enabled: Boolean = true,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("type", type.name)
        put("title", title)
        put("url", url)
        put("query", query)
        putOpt("targetPrice", targetPrice)
        put("notifyOnDrop", notifyOnDrop)
        putOpt("minPrice", minPrice)
        putOpt("maxPrice", maxPrice)
        put("strictMatch", strictMatch)
        put("excludeWords", excludeWords)
        putOpt("lastPrice", lastPrice)
        putOpt("lowestPrice", lowestPrice)
        put("lastStore", lastStore)
        put("lastUrl", lastUrl)
        put("lastChecked", lastChecked)
        put("lastError", lastError)
        put("enabled", enabled)
        val h = JSONArray()
        history.forEach { h.put(JSONArray().put(it.time).put(it.price)) }
        put("history", h)
    }

    companion object {
        private fun JSONObject.dbl(k: String): Double? =
            if (has(k) && !isNull(k)) optDouble(k).takeIf { !it.isNaN() } else null

        fun fromJson(o: JSONObject): TrackedItem {
            val h = o.optJSONArray("history") ?: JSONArray()
            val hist = (0 until h.length()).mapNotNull { i ->
                h.optJSONArray(i)?.let { PricePoint(it.optLong(0), it.optDouble(1)) }
            }
            return TrackedItem(
                id = o.getString("id"),
                type = runCatching { TrackType.valueOf(o.optString("type")) }.getOrDefault(TrackType.URL),
                title = o.optString("title"),
                url = o.optString("url"),
                query = o.optString("query"),
                targetPrice = o.dbl("targetPrice"),
                notifyOnDrop = o.optBoolean("notifyOnDrop", true),
                minPrice = o.dbl("minPrice"),
                maxPrice = o.dbl("maxPrice"),
                strictMatch = o.optBoolean("strictMatch", true),
                excludeWords = o.optString("excludeWords"),
                lastPrice = o.dbl("lastPrice"),
                lowestPrice = o.dbl("lowestPrice"),
                lastStore = o.optString("lastStore"),
                lastUrl = o.optString("lastUrl"),
                lastChecked = o.optLong("lastChecked"),
                lastError = o.optString("lastError"),
                history = hist,
                enabled = o.optBoolean("enabled", true),
            )
        }
    }
}

data class SearchResult(
    val title: String,
    val price: Double,
    val url: String,
    val source: String,
)

/**
 * Bir arama kaynağı (site). searchUrl içinde {q} aranan kelimeyle değiştirilir.
 * Seçiciler boşsa otomatik (sezgisel) ayrıştırma kullanılır.
 */
data class SourceProfile(
    val id: String,
    val name: String,
    val searchUrl: String,
    val kind: String = "html", // "html" veya "trendyol_api"
    val itemSelector: String = "",
    val titleSelector: String = "",
    val priceSelector: String = "",
    val linkSelector: String = "",
    val enabled: Boolean = true,
    val builtin: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("searchUrl", searchUrl); put("kind", kind)
        put("itemSelector", itemSelector); put("titleSelector", titleSelector)
        put("priceSelector", priceSelector); put("linkSelector", linkSelector)
        put("enabled", enabled)
    }

    companion object {
        fun fromJson(o: JSONObject) = SourceProfile(
            id = o.getString("id"),
            name = o.optString("name"),
            searchUrl = o.optString("searchUrl"),
            kind = o.optString("kind", "html"),
            itemSelector = o.optString("itemSelector"),
            titleSelector = o.optString("titleSelector"),
            priceSelector = o.optString("priceSelector"),
            linkSelector = o.optString("linkSelector"),
            enabled = o.optBoolean("enabled", true),
            builtin = false,
        )
    }
}

data class SearchFilter(
    val minPrice: Double? = null,
    val maxPrice: Double? = null,
    val strict: Boolean = true,
    val exclude: String = "",
)
