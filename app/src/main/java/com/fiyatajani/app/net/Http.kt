package com.fiyatajani.app.net

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

object Http {
    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun get(url: String, json: Boolean = false): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .header("Accept-Language", "tr-TR,tr;q=0.9,en;q=0.7")
            .header(
                "Accept",
                if (json) "application/json, text/plain, */*"
                else "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
            )
            .build()
        client.newCall(req).execute().use { r ->
            if (r.code == 403 || r.code == 429 || r.code == 503) throw BlockedException(r.code)
            if (!r.isSuccessful) {
                throw IOException(
                    when (r.code) {
                        403, 429 -> "Site erişimi engelledi (${r.code})"
                        404 -> "Sayfa bulunamadı (404)"
                        else -> "HTTP ${r.code}"
                    }
                )
            }
            return r.body?.string() ?: ""
        }
    }
}

class BlockedException(code: Int) : IOException("Site erişimi engelledi ($code)")
