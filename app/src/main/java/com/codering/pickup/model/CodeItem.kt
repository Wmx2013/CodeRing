package com.codering.pickup.model

/** 一条码。key = 类型|来源|码，用于去重与已取标记。 */
data class CodeItem(
    val code: String,
    val source: String,
    val kind: String,
    val atMs: Long,
    val used: Boolean = false,
) {
    val key: String get() = "$kind|$source|$code"

    companion object {
        const val PICKUP = "pickup"
        const val MEAL = "meal"
        const val EVENT = "event"
        const val OTHER = "other"
    }
}
