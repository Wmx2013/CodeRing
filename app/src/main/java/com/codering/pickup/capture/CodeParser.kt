package com.codering.pickup.capture

/**
 * 从短信 / 通知文字里提取取件码、取餐码。
 *
 * 只做"看到关键词就在附近找一串码"这一件事，识别不出就返回 null，绝不猜。
 * 纯 Kotlin、无 Android 依赖，方便单独测试。
 */
object CodeParser {

    data class Parsed(val code: String, val source: String, val kind: String)

    /** 出现这些词，说明这条通知/短信可能带码。 */
    private val KEYWORD = Regex("取件码|取货码|提货码|领件码|取餐码|餐码|取件|取货|取餐|出餐|取货号|排队号|叫号|取票码|入场码|电子票|门票")

    /** 码的形态：8-2-3021 / 12-4-5566 / 123456 / A16 / JD0012 等。 */
    private val CANDIDATE = Regex("[A-Za-z]{0,3}-?\\d[\\d\\-]{1,12}|[A-Za-z]\\d{2,4}")

    private val SOURCES: List<Pair<String, String>> = listOf(
        "菜鸟驿站" to "pickup", "菜鸟" to "pickup", "丰巢" to "pickup", "快递柜" to "pickup",
        "妈妈驿站" to "pickup", "快递超市" to "pickup", "驿站" to "pickup",
        "京东" to "pickup", "顺丰" to "pickup", "中通" to "pickup", "圆通" to "pickup",
        "韵达" to "pickup", "申通" to "pickup", "极兔" to "pickup", "邮政" to "pickup",
        "美团" to "meal", "饿了么" to "meal", "麦当劳" to "meal", "肯德基" to "meal",
        "瑞幸" to "meal", "星巴克" to "meal", "喜茶" to "meal", "奈雪" to "meal",
        "蜜雪" to "meal", "霸王茶姬" to "meal", "华莱士" to "meal", "汉堡王" to "meal",
        "德克士" to "meal", "海底捞" to "meal", "老乡鸡" to "meal", "塔斯汀" to "meal",
        "库迪" to "meal", "古茗" to "meal", "茶百道" to "meal",
        "大麦" to "event", "猫眼" to "event", "秀动" to "event", "纷玩岛" to "event",
        "演唱会" to "event", "音乐节" to "event", "话剧" to "event", "漫展" to "event",
        "电影票" to "event", "影城" to "event", "取票码" to "event", "入场码" to "event",
    )

    fun parse(raw: String?): Parsed? {
        if (raw.isNullOrBlank()) return null
        val text = raw.replace('\u00A0', ' ').replace('\u3000', ' ').trim()
        if (text.length < 4) return null

        val keyword = KEYWORD.find(text) ?: return null
        val (source, sourceKind) = detectSource(text)

        val kind = when {
            text.contains("演唱会") || text.contains("音乐节") || text.contains("话剧") ||
                text.contains("门票") || text.contains("取票码") || text.contains("入场码") ||
                text.contains("电子票") || text.contains("电影票") || text.contains("演出") ||
                text.contains("漫展") -> "event"
            text.contains("取餐") || text.contains("餐码") || text.contains("出餐") ||
                text.contains("排队") || text.contains("叫号") -> "meal"
            text.contains("取件") || text.contains("取货") || text.contains("提货") ||
                text.contains("快递") || text.contains("驿站") || text.contains("柜") -> "pickup"
            sourceKind == "meal" -> "meal"
            sourceKind == "pickup" -> "pickup"
            else -> "other"
        }

        val code = pickCode(text, keyword.range.first) ?: return null
        return Parsed(code = code, source = source, kind = kind)
    }

    /** 先在关键词之后 32 个字里找，找不到再看整条文本。 */
    private fun pickCode(text: String, keywordStart: Int): String? {
        val start = keywordStart.coerceIn(0, text.length)
        val end = minOf(text.length, start + 32)
        val window = text.substring(start, end)

        val inWindow = candidates(window)
        val dashed = inWindow.firstOrNull { it.contains('-') }
        if (dashed != null) return dashed
        inWindow.firstOrNull()?.let { return it }

        val whole = candidates(text)
        return whole.firstOrNull { it.contains('-') } ?: whole.firstOrNull()
    }

    private fun candidates(text: String): List<String> =
        CANDIDATE.findAll(text.uppercase())
            .map { it.value.trim('-', ' ') }
            .filter { plausible(it) }
            .toList()

    private fun plausible(token: String): Boolean {
        if (token.length < 3 || token.length > 14) return false
        val digits = token.count { it.isDigit() }
        if (digits < 2) return false
        // 11 位且以 1 开头多半是手机号
        if (digits == 11 && token.startsWith("1")) return false
        // 纯数字超过 9 位多半是订单号，不适合当取件码显示
        if (token.all { it.isDigit() } && token.length > 9) return false
        return true
    }

    private fun detectSource(text: String): Pair<String, String?> {
        for ((name, kind) in SOURCES) {
            if (text.contains(name, ignoreCase = true)) return name to kind
        }
        return "手动" to null
    }

    fun kindLabel(kind: String): String = when (kind) {
        "pickup" -> "取件码"
        "meal" -> "取餐码"
        "event" -> "门票 / 演出"
        else -> "码"
    }
}
