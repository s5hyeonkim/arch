package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldKindConvertTest {
    @Test
    fun numberFamily_preservesValueAndMoneyCode() {
        val money = GraphWire.moneyField("가격", "JPY", 1500.0)
        val num = FieldKindConvert.convert(money, "number")
        assertEquals("number", GraphWire.kindOf(num))
        assertEquals(1500.0, num["value"])
        val back = FieldKindConvert.convert(num, "money", like = money)
        assertEquals("JPY", GraphWire.moneyCode(back))
        assertEquals(1500.0, back["value"])
    }

    @Test
    fun percent_score_roundTrip() {
        val p = GraphWire.field("비율", "percent", 40.0)
        val s = FieldKindConvert.convert(p, "score", like = mapOf("type" to mapOf("kind" to "score", "max" to 100)))
        assertEquals(40.0, s["value"])
        assertEquals(100, GraphWire.typeInt(s, "max"))
    }

    @Test
    fun items_text() {
        val items = GraphWire.field("노즈", "items", listOf("복숭아", "자두"))
        val text = FieldKindConvert.convert(items, "text")
        assertEquals("복숭아, 자두", text["value"])
        val back = FieldKindConvert.convert(text, "items")
        assertEquals(listOf("복숭아", "자두"), back["value"])
    }

    @Test
    fun choice_choices() {
        val one = GraphWire.choiceField("테마", listOf("골목", "야경"), value = "골목", subtree = true)
        val multi = FieldKindConvert.convert(one, "choices")
        assertEquals("choices", GraphWire.kindOf(multi))
        assertEquals(listOf("골목"), multi["value"])
        assertTrue(ScopeFields.isSubtree(multi))
        val back = FieldKindConvert.convert(multi, "choice")
        assertEquals("골목", back["value"])
    }

    @Test
    fun items_toChoices_buildsOptionsFromValues() {
        val items = GraphWire.field("동행", "items", listOf("친구", "가족"))
        val multi = FieldKindConvert.convert(items, "choices")
        assertEquals("choices", GraphWire.kindOf(multi))
        assertEquals(listOf("친구", "가족"), multi["value"])
        assertEquals(listOf("친구", "가족"), GraphWire.optionsOf(multi))
        val text = FieldKindConvert.convert(GraphWire.field("동행", "text", "친구, 동료"), "choices")
        assertEquals(listOf("친구", "동료"), text["value"])
        assertEquals(listOf("친구", "동료"), GraphWire.optionsOf(text))
    }

    @Test
    fun place_toText() {
        val place = GraphWire.field(
            "가게",
            "place",
            mapOf("name" to "을지면옥", "lat" to 1.0, "lng" to 2.0),
        )
        val text = FieldKindConvert.convert(place, "text")
        assertEquals("을지면옥", text["value"])
    }

    @Test
    fun incompatible_clearsValue() {
        val memo = GraphWire.field("메모", "text", "맛있음")
        val num = FieldKindConvert.convert(memo, "number")
        assertEquals("number", GraphWire.kindOf(num))
        assertNull(num["value"])
    }

    @Test
    fun check_text() {
        val ck = GraphWire.field("다녀옴", "check", true)
        assertEquals("네", FieldKindConvert.convert(ck, "text")["value"])
        assertEquals(true, FieldKindConvert.convert(GraphWire.field("a", "text", "네"), "check")["value"])
    }
}
