package com.arch.sns.core.domain.graph

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
    fun captionsOneSentencePerPhotoElseSummary() {
        val a = GraphBlock("a", "여행", "교토", createdAt = 1, photos = listOf("p1", "p2", "p3"), body = "비가 왔다. 찻집에 갔다!\n해가 났다")
        val b = GraphBlock("b", "맛집", "빈대떡", createdAt = 2, photos = listOf("q1", "q2"), subtitle = "녹두")
        val c = GraphBlock("c", "맛집", "삼계탕", createdAt = 3, photos = listOf("r1"))
        val d = GraphBlock("d", "여행", "짧은 글", createdAt = 4, photos = listOf("s1", "s2"), body = "한 줄만")
        val f = RecordCinema.playlist(ConnectionGraph(listOf(a, b, c, d)), null)
        assertEquals(listOf("비가 왔다.", "찻집에 갔다!", "해가 났다", "녹두", "녹두", null, "한 줄만", null), f.map { it.caption })
        assertEquals("여행", f.first().keyword)
    }

    @Test
    fun scenesHaveOpeningAndChapterPerDay() {
        val root = GraphBlock("r", "여행", "교토 사흘")
        val d1 = GraphBlock("d1", "일정", "첫날", parentId = "r", createdAt = at(2026, 4, 2, 10, 0), photos = listOf("a", "b"))
        val d2 = GraphBlock("d2", "일정", "둘째 날", parentId = "r", createdAt = at(2026, 4, 3, 9, 0), photos = listOf("c"),
            wire = listOf(GraphWire.field("장소", "place", mapOf("name" to "긴카쿠지", "area" to "교토 사쿄구", "x" to 135.79, "y" to 35.02))))
        val g = ConnectionGraph(listOf(root, d1, d2))
        val frames = RecordCinema.playlist(g, root)
        val sc = RecordCinema.scenes(g, frames, "교토 사흘", zone)
        val open = sc.first() as RecordCinema.Scene.Opening
        assertEquals(3, open.photos); assertEquals(2, open.records)
        assertEquals(java.time.LocalDate.of(2026, 4, 2), open.from)
        assertEquals(java.time.LocalDate.of(2026, 4, 3), open.to)
        val chapters = sc.filterIsInstance<RecordCinema.Scene.Chapter>()
        assertEquals(listOf(1, 2), chapters.map { it.day })
        assertEquals(listOf(null, "사쿄구"), chapters.map { it.area })
        assertEquals(6, sc.size) // 오프닝, 장, 사진, 사진, 장, 사진
        // 기간이 15일을 넘으면 DAY 번호 없음.
        val far = GraphBlock("d3", "일정", "나중", parentId = "r", createdAt = at(2026, 5, 1, 9, 0), photos = listOf("z"))
        val g2 = ConnectionGraph(listOf(root, d1, d2, far))
        val sc2 = RecordCinema.scenes(g2, RecordCinema.playlist(g2, root), "교토", zone)
        assertTrue(sc2.filterIsInstance<RecordCinema.Scene.Chapter>().all { it.day == null })
        // 크레딧: 기록 순서, 핀.
        val cr = RecordCinema.credits(g, frames)
        assertEquals(listOf("첫날", "둘째 날"), cr.records)
        assertEquals(listOf("첫날", "둘째 날"), cr.entries.map { it.second })
        assertEquals(frames.minOf { it.at }, cr.from)
        assertEquals(frames.maxOf { it.at }, cr.to)
        assertEquals(listOf(135.79 to 35.02), cr.pins)
        assertEquals(listOf("" to 2), cr.writers)
    }

    @Test
    fun oneDayHasNoChapterCard() {
        val a = GraphBlock("a", "맛집", "점심", createdAt = at(2026, 4, 2, 12, 0), photos = listOf("p"))
        val b = GraphBlock("b", "카페", "커피", createdAt = at(2026, 4, 2, 15, 0), photos = listOf("q"))
        val g = ConnectionGraph(listOf(a, b))
        val sc = RecordCinema.scenes(g, RecordCinema.playlist(g, null), "하루", zone)
        assertTrue(sc.none { it is RecordCinema.Scene.Chapter })
        assertEquals(3, sc.size)
    }

    @Test
    fun durationsAndClock() {
        val f = listOf(RecordCinema.Frame("p", "a", "t", 0, caption = "가".repeat(20)), RecordCinema.Frame("q", "a", "t", 0, caption = "가".repeat(200)))
        assertEquals(5_000L, RecordCinema.durationMs(RecordCinema.Scene.Photo(0), f))
        assertEquals(7_000L, RecordCinema.durationMs(RecordCinema.Scene.Photo(1), f))
        assertEquals("01:12", RecordCinema.clock(72_400))
    }

    @Test
    fun stampFormat() {
        assertEquals("26.11.23  19:12", RecordCinema.stamp(at(2026, 11, 23, 19, 12), zone))
    }
}
