package com.codering.pickup

import com.codering.pickup.capture.CodeParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CodeParserTest {

    @Test
    fun `菜鸟驿站取件码带横杠`() {
        val p = CodeParser.parse("【菜鸟驿站】您的包裹已到XX驿站，取件码 8-2-3021，请及时领取")
        assertEquals("8-2-3021", p?.code)
        assertEquals("菜鸟驿站", p?.source)
        assertEquals("pickup", p?.kind)
    }

    @Test
    fun `丰巢六位数字`() {
        val p = CodeParser.parse("【丰巢】您的快递已入柜，取件码：381902，请24小时内取出")
        assertEquals("381902", p?.code)
        assertEquals("丰巢", p?.source)
        assertEquals("pickup", p?.kind)
    }

    @Test
    fun `美团取餐码`() {
        val p = CodeParser.parse("美团外卖：您的订单已出餐，取餐码 A16，请到店取餐")
        assertEquals("A16", p?.code)
        assertEquals("美团", p?.source)
        assertEquals("meal", p?.kind)
    }

    @Test
    fun `瑞幸取餐码`() {
        val p = CodeParser.parse("瑞幸咖啡 取餐码 3208 请到吧台取餐")
        assertEquals("3208", p?.code)
        assertEquals("瑞幸", p?.source)
        assertEquals("meal", p?.kind)
    }

    @Test
    fun `手机号不会当成取件码`() {
        assertNull(CodeParser.parse("快递员电话 13800138000 正在派送"))
    }

    @Test
    fun `没有关键词不识别`() {
        assertNull(CodeParser.parse("今天天气不错，记得带伞"))
    }
}
