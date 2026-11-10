package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyValueHintsTest {
    private fun b(id: String, kw: String, at: Long, vararg f: Map<String, Any?>) =
        GraphBlock(id = id, keyword = kw, title = id, createdAt = at, updatedAt = at, wire = f.toList())

    private val graph = ConnectionGraph(
        listOf(
            b("a", "독서", 1, GraphWire.field("저자", "text", "헤르만 헤세"), GraphWire.field("장르", "items", listOf("소설", "고전"))),
            b("b", "독서", 2, GraphWire.field("저자", "text", "헤르만 헤세"), GraphWire.field("장르", "items", listOf("소설"))),
            b("c", "독서", 3, GraphWire.field("저자", "text", "한강"), GraphWire.moneyField("가격", "KRW", 15000.0)),
            b("d", "여행", 4, GraphWire.field("저장 위치", "text", "앨범"), GraphWire.field("읽은 곳", "place", mapOf("name" to "교보문고", "kakaoId" to "1"))),
        ),
    )

    @Test
    fun keysFromSameKeywordFirstWithKind() {
        val keys = KeyValueHints.keySuggestions(graph, "독서", "저", exclude = emptySet())
        assertEquals("저자", keys.first().key) // 같은 종류에서 쓴 키가 먼저
        assertEquals("text", keys.first().kind)
        assertTrue(keys.any { it.key == "저장 위치" && !it.sameKeyword })
        val price = KeyValueHints.keySuggestions(graph, "독서", "가", exclude = emptySet()).single()
        assertEquals("money", price.kind)
        assertTrue(KeyValueHints.keySuggestions(graph, "독서", "저자", exclude = setOf("저자")).none { it.key == "저자" })
    }

    @Test
    fun valuesByUseAndItemsAndPlace() {
        assertEquals(listOf("헤르만 헤세", "한강"), KeyValueHints.valueSuggestions(graph, "저자", "text", "").map { it.text })
        assertEquals(listOf("고전"), KeyValueHints.valueSuggestions(graph, "장르", "items", "소설, ").map { it.text })
        assertEquals("소설, 고전, ", KeyValueHints.applyItem("소설, 고", "고전"))
        val place = KeyValueHints.valueSuggestions(graph, "읽은 곳", "place", "교보").single()
        assertEquals("1", place.place?.get("kakaoId"))
        assertTrue(KeyValueHints.valueSuggestions(graph, "가격", "money", "").isEmpty())
    }

    @Test
    fun splitKeyValue() {
        assertEquals("저자" to "헤르만 헤세", KeyValueHints.splitKeyValue("저자: 헤르만 헤세"))
        assertEquals("저자" to "", KeyValueHints.splitKeyValue("저자:"))
        assertNull(KeyValueHints.splitKeyValue("저자"))
        assertNull(KeyValueHints.splitKeyValue(": 값"))
    }
}
