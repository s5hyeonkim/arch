package com.arch.sns.core.domain.graph

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class RecordCinemaTest {
    private val zone = ZoneId.of("Asia/Seoul")
    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int) =
        ZonedDateTime.of(y, m, d, h, min, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun playlistWhenOrderNotPreorder() {
        // 트리: 서울 → 2일차(늦게) → 맛집, 1일차(먼저) → 카페. preorder면 2일차가 먼저지만 언제순은 1일차.
        val seoul = GraphBlock("seoul", "국내여행", "서울")
        val day2 = GraphBlock("d2", "일정", "2일차", parentId = "seoul", createdAt = at(2026, 11, 20, 9, 0), photos = listOf("p2"))
        val day1 = GraphBlock("d1", "일정", "1일차", parentId = "seoul", createdAt = at(2026, 11, 18, 9, 0), photos = listOf("p1a", "p1b"))
        val cafe = GraphBlock("c1", "카페", "학동", parentId = "d1", createdAt = at(2026, 11, 18, 14, 0), photos = listOf("pc"))
        val noPhoto = GraphBlock("x", "메모", "글만", parentId = "seoul", createdAt = at(2026, 11, 19, 12, 0))
        val graph = ConnectionGraph(listOf(seoul, day2, day1, cafe, noPhoto))
        val frames = RecordCinema.playlist(graph, seoul)
        assertEquals(listOf("p1a", "p1b", "pc", "p2"), frames.map { it.photo })
        assertEquals(listOf("d1", "d1", "c1", "d2"), frames.map { it.blockId })
    }

    @Test
    fun playlistWholeGraphWhenWithinNull() {
        val a = GraphBlock("a", "맛집", "A", createdAt = 2, photos = listOf("pa"))
        val b = GraphBlock("b", "맛집", "B", createdAt = 1, photos = listOf("pb"))
        assertEquals(listOf("pb", "pa"), RecordCinema.playlist(ConnectionGraph(listOf(a, b)), null).map { it.photo })
    }

    @Test
    fun stampFormat() {
        assertEquals("26.11.23  19:12", RecordCinema.stamp(at(2026, 11, 23, 19, 12), zone))
    }
}
