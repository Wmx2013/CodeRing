package com.codering.pickup.data

import android.content.Context
import com.codering.pickup.model.CodeItem
import com.codering.pickup.protocol.Json

/**
 * 本地存储：SharedPreferences 里存一段 JSON 数组。
 *
 * 不做网络、不上传，卸载即清空。最多保留 [MAX_ITEMS] 条，超出丢最旧的。
 */
class CodeStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("codering", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    fun items(): List<CodeItem> {
        val raw = prefs.getString(KEY_ITEMS, null) ?: return emptyList()
        return try {
            Json.parseArray(raw).mapNotNull { entry ->
                val obj = entry as? Map<*, *> ?: return@mapNotNull null
                val code = Json.asString(obj["c"]) ?: return@mapNotNull null
                CodeItem(
                    code = code,
                    source = Json.asString(obj["s"]) ?: "手动",
                    kind = Json.asString(obj["p"]) ?: "other",
                    atMs = Json.asLong(obj["t"]) ?: 0L,
                    used = Json.asBoolean(obj["u"]) ?: false,
                )
            }
        } catch (t: Throwable) {
            emptyList()
        }
    }

    /** 返回 true 表示确实新增了一条；重复的码会刷新时间并移到最前。 */
    fun add(item: CodeItem): Boolean {
        val current = items().toMutableList()
        val existing = current.indexOfFirst { it.key == item.key }
        if (existing >= 0) {
            current.removeAt(existing)
            current.add(0, item)
            save(current.take(MAX_ITEMS))
            return false
        }
        current.add(0, item)
        save(current.take(MAX_ITEMS))
        return true
    }

    fun markUsed(key: String) {
        save(items().map { if (it.key == key) it.copy(used = true) else it })
    }

    fun markUnused(key: String) {
        save(items().map { if (it.key == key) it.copy(used = false) else it })
    }

    fun remove(key: String) {
        save(items().filterNot { it.key == key })
    }

    fun clear() {
        save(emptyList())
    }

    private fun save(list: List<CodeItem>) {
        val json = list.joinToString(prefix = "[", postfix = "]", separator = ",") { item ->
            Json.obj(
                listOf(
                    "c" to item.code,
                    "s" to item.source,
                    "p" to item.kind,
                    "t" to item.atMs,
                    "u" to item.used,
                )
            )
        }
        prefs.edit().putString(KEY_ITEMS, json).apply()
    }

    private companion object {
        const val KEY_ITEMS = "items_v1"
        const val KEY_ENABLED = "enabled"
        const val MAX_ITEMS = 30
    }
}
