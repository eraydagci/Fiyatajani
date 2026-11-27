package com.fiyatajani.app.net

import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.nodes.Document

/** schema.org JSON-LD yardımcıları (Product, ItemList, Offer). Çoğu mağaza bunu sayfaya gömer. */
object Ld {
    fun objects(doc: Document): List<JSONObject> {
        val out = mutableListOf<JSONObject>()
        for (s in doc.select("script[type=application/ld+json]")) {
            val txt = s.data().trim()
            if (txt.isEmpty()) continue
            try {
                collect(if (txt.startsWith("[")) JSONArray(txt) else JSONObject(txt), out)
            } catch (_: Exception) {
            }
        }
        return out
    }

    private fun collect(any: Any?, out: MutableList<JSONObject>) {
        when (any) {
            is JSONArray -> for (i in 0 until any.length()) collect(any.opt(i), out)
            is JSONObject -> {
                out.add(any)
                any.opt("@graph")?.let { collect(it, out) }
            }
        }
    }

    fun typeIs(o: JSONObject, t: String): Boolean = when (val v = o.opt("@type")) {
        is String -> v.equals(t, ignoreCase = true)
        is JSONArray -> (0 until v.length()).any { v.optString(it).equals(t, ignoreCase = true) }
        else -> false
    }

    fun offerPrice(offers: Any?): Double? = when (offers) {
        is JSONObject -> num(offers.opt("price"))
            ?: num(offers.opt("lowPrice"))
            ?: offers.optJSONObject("priceSpecification")?.let { num(it.opt("price")) }
            ?: offerPrice(offers.opt("offers"))
        is JSONArray -> (0 until offers.length()).mapNotNull { offerPrice(offers.opt(it)) }.minOrNull()
        else -> null
    }

    private fun num(v: Any?): Double? = when (v) {
        is Number -> v.toDouble().takeIf { it > 0 }
        is String -> PriceParser.parseNumber(v)?.takeIf { it > 0 }
        else -> null
    }
}
