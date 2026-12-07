package com.codering.pickup.model

/**
 * 一条待取/待取的码。
 *
 * [kind] 取值：pickup（取件码）、meal（取餐码）、other（其他数字码）。
 * [key] 用来在手机端和手环之间指代同一条记录，不参与显示。
 */
data class CodeItem(
    val code: String,
    val source: String,
    val kind: String,
    val atMs: Long,
    val used: Boolean = false,
) {
    val key: String get() = kind + "|" + source + "|" + code
}
