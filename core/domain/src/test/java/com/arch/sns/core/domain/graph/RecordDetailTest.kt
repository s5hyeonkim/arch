package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Test

class RecordDetailTest {
    @Test
    fun narrowCellsPairOnlyWhenBothFitAndOrderStays() {
        val b = GraphBlock(
            "x", "맛집", "광장시장 빈대떡",
            wire = listOf(
                GraphWire.field("지역", "parent", mapOf("label" to "@지역 종로", "blockId" to "j")),
                GraphWire.field("가격", "money", 15000),
                GraphWire.field("점수", "score", 5),
                GraphWire.field("메뉴", "items", listOf("녹두 빈대떡", "마약김밥")),
                GraphWire.field("재방문", "check", true),
                GraphWire.field("한줄평", "text", "바삭하고 고소한데 줄이 너무 길었다"),
                GraphWire.field("다녀온 날", "date", "2026/11/14"),
                GraphWire.field("근처", "block", mapOf("label" to "@명소 경복궁", "blockId" to "p")),
                GraphWire.field("빈 칸", "text", ""),
            ),
        )
        val cells = RecordDetail.cells(b)
        assertEquals(listOf("가격", "점수", "메뉴", "재방문", "한줄평", "다녀온 날"), cells.map { it.key })
        assertEquals(listOf(listOf("가격", "점수"), listOf("메뉴"), listOf("재방문"), listOf("한줄평"), listOf("다녀온 날")), RecordDetail.rows(cells).map { r -> r.map { it.key } })
        assertEquals("26.11.14", cells.last().text)
        assertEquals("25.04.03 ~ 25.04.05", RecordDetail.dateLabel("2025/04/03~2025/04/05"))
        assertEquals("map.kakao.com", RecordDetail.domainOf("https://www.map.kakao.com/link?q=1"))
        // 이름이 8자를 넘으면 넓게
        assertEquals(true, RecordDetail.wide("아주아주긴항목이름", "number", "3"))
    }
}
