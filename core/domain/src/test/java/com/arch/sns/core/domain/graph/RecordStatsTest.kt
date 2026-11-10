package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordStatsTest {
    private val day = 86_400_000L

    private fun ramen(id: String, at: Long, price: Int, score: Int, menu: List<String>) = GraphBlock(
        id = id, keyword = "맛집", title = "이치란 라멘", createdAt = at, updatedAt = at,
        wire = listOf(
            GraphWire.moneyField("가격", "JPY", price.toDouble()),
            GraphWire.field("점수", "number", score),
            GraphWire.field("메뉴", "items", menu),
            GraphWire.field("메모", "text", "맛있음 $id"),
        ),
    )

    @Test
    fun numbersMoneyAndFrequentValues() {
        val s = RecordStats.of(listOf(ramen("b", 22 * day, 1590, 5, listOf("돈코츠", "차슈")), ramen("a", 1 * day, 1290, 4, listOf("돈코츠", "달걀"))))!!
        assertEquals(2, s.count)
        assertEquals(21.0, s.everyDays!!, 0.001)
        val price = s.fields.first { it.key == "가격" } as FieldStat.Numeric
        assertEquals("엔", price.unit)
        assertEquals(1440.0, price.average, 0.001)
        assertEquals(300.0, price.change, 0.001)
        assertEquals(2880.0, price.total, 0.001)
        val score = s.fields.first { it.key == "점수" } as FieldStat.Numeric
        assertEquals(listOf(4.0, 5.0), score.points.map { it.second })
        val menu = s.fields.first { it.key == "메뉴" } as FieldStat.Frequent
        assertEquals("돈코츠" to 2, menu.top.first())
        // 한 번씩만 나온 글은 빼고, 링크 칸도 뺀다.
        assertTrue(s.fields.none { it.key == "메모" })
    }

    @Test
    fun needsTwoRecords() {
        assertNull(RecordStats.of(listOf(ramen("a", 0, 1, 1, emptyList()))))
    }
}
