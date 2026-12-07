package com.codering.pickup.protocol

import com.codering.pickup.model.CodeItem

/**
 * 手机 ↔ 手环 的极简协议，UTF-8 JSON。
 *
 * 手机 → 手环：
 *   {"v":1,"k":"state","id":"...","ts":...,"items":[{"i":"key","c":"8-2-3021","s":"菜鸟驿站","p":"pickup"}]}
 * 手环 → 手机：
 *   {"v":1,"k":"hello"}                 手环页面打开，请求一次全量
 *   {"v":1,"k":"used","i":"key"}        手环上点了"已取"
 *   {"v":1,"k":"del","i":"key"}         手环上删掉一条
 */
object CodeProtocol {

    const val VERSION = 1

    /** 手环按分类只显示前几条，手机端保留全部，所以这里多带一些。 */
    const val MAX_ITEMS = 20

    fun state(items: List<CodeItem>, id: String, ts: Long): String {
        val visible = items
            .filter { !it.used }
            .sortedByDescending { it.atMs }
            .take(MAX_ITEMS)
            .map {
                Json.obj(
                    listOf(
                        "i" to it.key,
                        "c" to it.code,
                        "s" to it.source,
                        "p" to it.kind,
                    )
                )
            }
        return Json.obj(
            listOf(
                "v" to VERSION,
                "k" to "state",
                "id" to id,
                "ts" to ts,
                "n" to items.count { !it.used },
                "items" to visible,
            )
        )
    }

    sealed interface Inbound {
        val id: String?
    }

    data class Hello(override val id: String?) : Inbound
    data class Used(val key: String, override val id: String?) : Inbound
    data class Del(val key: String, override val id: String?) : Inbound
    data class Ack(override val id: String?) : Inbound
    data object Unknown : Inbound {
        override val id: String? = null
    }

    fun decode(text: String): Inbound {
        val root = try {
            Json.parseObject(text)
        } catch (t: Throwable) {
            return Unknown
        }
        val id = Json.asString(root["id"])
        return when (Json.asString(root["k"])) {
            "hello" -> Hello(id)
            "used" -> Json.asString(root["i"])?.let { Used(it, id) } ?: Unknown
            "del" -> Json.asString(root["i"])?.let { Del(it, id) } ?: Unknown
            "ack" -> Ack(id)
            else -> Unknown
        }
    }

    fun ack(refId: String?, ts: Long): String = Json.obj(
        listOf(
            "v" to VERSION,
            "k" to "ack",
            "id" to "ack-$ts",
            "ref" to refId,
            "ts" to ts,
        )
    )
}
