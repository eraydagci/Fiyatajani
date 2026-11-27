package com.fiyatajani.app.net

import java.util.Locale

/** Türk lirası fiyat metinlerini sayıya çevirir: "1.234,56 TL", "₺1.299", "999 TL" ... */
object PriceParser {
    val TR: Locale = Locale("tr", "TR")

    private val afterRe =
        Regex("""(\d{1,3}(?:\.\d{3})+|\d+)(?:,(\d{1,2}))?\s*(?:TL\b|₺|TRY\b)""", RegexOption.IGNORE_CASE)
    private val beforeRe =
        Regex("""(?:₺|TL)\s*(\d{1,3}(?:\.\d{3})+|\d+)(?:,(\d{1,2}))?""")

    /** Metin içindeki ilk TL fiyatını bulur. */
    fun findPrice(text: String): Double? {
        val t = text.replace(' ', ' ').replace(' ', ' ').replace(' ', ' ')
        val a = afterRe.find(t)
        val b = beforeRe.find(t)
        val m = listOfNotNull(a, b).minByOrNull { it.range.first } ?: return null
        val v = toDouble(m.groupValues[1], m.groupValues[2])
        return if (v > 0) v else null
    }

    private fun toDouble(intPart: String, dec: String): Double {
        val whole = intPart.replace(".", "").toDoubleOrNull() ?: 0.0
        val frac = if (dec.isNotEmpty()) dec.padEnd(2, '0').toInt() / 100.0 else 0.0
        return whole + frac
    }

    /** "1234.56", "1.234,56", "1299" gibi serbest sayı metinleri (JSON-LD, meta, kullanıcı girişi). */
    fun parseNumber(raw: String): Double? {
        val s0 = raw.trim().replace(Regex("[^0-9.,]"), "")
        if (s0.isEmpty()) return null
        val lastDot = s0.lastIndexOf('.')
        val lastComma = s0.lastIndexOf(',')
        val s = when {
            lastDot >= 0 && lastComma >= 0 ->
                if (lastComma > lastDot) s0.replace(".", "").replace(',', '.') else s0.replace(",", "")
            lastComma >= 0 ->
                if (s0.count { it == ',' } > 1) s0.replace(",", "") else s0.replace(',', '.')
            lastDot >= 0 ->
                if (s0.count { it == '.' } > 1 || s0.length - lastDot - 1 == 3) s0.replace(".", "") else s0
            else -> s0
        }
        return s.toDoubleOrNull()
    }

    fun format(p: Double?): String = if (p == null) "—" else String.format(TR, "%,.2f ₺", p)

    fun plain(p: Double): String =
        if (p % 1.0 == 0.0) p.toLong().toString() else String.format(TR, "%.2f", p)
}
