package com.fiyatajani.app.data

import android.content.Context
import android.content.SharedPreferences
import com.fiyatajani.app.model.SourceProfile
import com.fiyatajani.app.model.TrackedItem
import com.fiyatajani.app.net.Sources
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray

/** Takip listesi — telefonda yerel olarak saklanır. */
object Store {
    private lateinit var prefs: SharedPreferences
    private val _items = MutableStateFlow<List<TrackedItem>>(emptyList())
    val items: StateFlow<List<TrackedItem>> = _items

    @Volatile
    private var inited = false

    fun init(ctx: Context) {
        if (inited) return
        synchronized(this) {
            if (inited) return
            prefs = ctx.applicationContext.getSharedPreferences("store", Context.MODE_PRIVATE)
            _items.value = load()
            inited = true
        }
    }

    private fun load(): List<TrackedItem> {
        val a = runCatching { JSONArray(prefs.getString("items", "[]")) }.getOrDefault(JSONArray())
        return (0 until a.length()).mapNotNull { i ->
            runCatching { TrackedItem.fromJson(a.getJSONObject(i)) }.getOrNull()
        }
    }

    @Synchronized
    private fun save(list: List<TrackedItem>) {
        _items.value = list
        val a = JSONArray()
        list.forEach { a.put(it.toJson()) }
        prefs.edit().putString("items", a.toString()).apply()
    }

    fun get(id: String): TrackedItem? = _items.value.firstOrNull { it.id == id }

    @Synchronized
    fun add(item: TrackedItem) = save(_items.value + item)

    @Synchronized
    fun update(item: TrackedItem) = save(_items.value.map { if (it.id == item.id) item else it })

    @Synchronized
    fun remove(id: String) = save(_items.value.filterNot { it.id == id })
}

class AppSettings(ctx: Context) {
    private val p = ctx.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var intervalMinutes: Int
        get() = p.getInt("interval", 60)
        set(v) {
            p.edit().putInt("interval", v).apply()
        }

    var wifiOnly: Boolean
        get() = p.getBoolean("wifi_only", false)
        set(v) {
            p.edit().putBoolean("wifi_only", v).apply()
        }

    fun sources(): List<SourceProfile> =
        (Sources.builtin + customSources()).map { it.copy(enabled = p.getBoolean("src_${it.id}", it.enabled)) }

    fun enabledSources(): List<SourceProfile> = sources().filter { it.enabled }

    fun setEnabled(id: String, on: Boolean) {
        p.edit().putBoolean("src_$id", on).apply()
    }

    fun customSources(): List<SourceProfile> = runCatching {
        val a = JSONArray(p.getString("custom", "[]"))
        (0 until a.length()).map { SourceProfile.fromJson(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    fun addCustom(s: SourceProfile) = saveCustom(customSources() + s)

    fun removeCustom(id: String) = saveCustom(customSources().filterNot { it.id == id })

    private fun saveCustom(list: List<SourceProfile>) {
        val a = JSONArray()
        list.forEach { a.put(it.toJson()) }
        p.edit().putString("custom", a.toString()).apply()
    }
}
