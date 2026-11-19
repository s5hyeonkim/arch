package com.arch.sns.core.domain.graph

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class RecordTimelineTest {
    private val zone = ZoneId.of("Asia/Seoul")
    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int) = ZonedDateTime.of(y, m, d, h, min, 0, 0, zone).toInstant().toEpochMilli()
    private fun g(id: String, t: Long, sub: String? = null, st: PlanStatus? = null) =
        RecordPath.Group(listOf(GraphBlock(id, "명소", id, createdAt = t, subtitle = sub, planStatus = st)), t)

    @Test
    fun sortedByWhenWithOneHeadPerDay() {
        val now = at(2026, 11, 17, 9, 0)
        val list = listOf(
            g("a", at(2026, 11, 18, 14, 30), sub = "점심", st = PlanStatus.Planned),
            g("b", at(2026, 11, 18, 10, 0)),
            g("c", at(2026, 11, 20, 9, 5)),
            g("d", at(2026, 11, 18, 18, 0)),
            g("e", at(2027, 1, 3, 8, 0)),
        )
        val lines = RecordTimeline.lines(list, zone, now)
        val shape = lines.map {
            when (it) {
                is RecordTimeline.Day -> "[${it.label}${it.rel?.let { r -> " $r" } ?: ""}]"
                is RecordTimeline.Item -> "${it.group.id} ${it.time}"
            }
        }
        assertEquals(
            listOf("[11월 18일 수 내일]", "b 10:00", "a 14:30", "d 18:00", "[11월 20일 금]", "c 09:05", "[2027년 1월 3일 일]", "e 08:00"),
            shape,
        )
        val a = lines.filterIsInstance<RecordTimeline.Item>().first { it.group.id == "a" }
        assertEquals("점심", a.summary)
        assertEquals(PlanStatus.Planned, a.status)
    }

    @Test
    fun dropTimeFollowsNeighbours() {
        val day = LocalDate.of(2026, 11, 18)
        val others = listOf(at(2026, 11, 18, 10, 0), at(2026, 11, 18, 14, 30))
        fun hm(t: Long) = java.time.Instant.ofEpochMilli(t).atZone(zone).let { "%02d/%02d %02d:%02d".format(it.monthValue, it.dayOfMonth, it.hour, it.minute) }
        // 원래 시각이 이미 사이면 그대로(날짜만 그날로)
        assertEquals("11/18 12:00", hm(RecordTimeline.dropTime(others, 1, at(2026, 11, 20, 12, 0), day, zone)))
        // 사이가 아니면 가운데 10분 단위: 10:00~14:30 → 12:15 → 12:20
        assertEquals("11/18 12:20", hm(RecordTimeline.dropTime(others, 1, at(2026, 11, 18, 18, 0), day, zone)))
        // 맨 끝: 마지막 + 1시간
        assertEquals("11/18 15:30", hm(RecordTimeline.dropTime(others, 2, at(2026, 11, 18, 9, 0), day, zone)))
        // 맨 앞: 첫 기록 − 1시간
        assertEquals("11/18 09:00", hm(RecordTimeline.dropTime(others, 0, at(2026, 11, 18, 11, 0), day, zone)))
        // 23:59를 넘지 않음
        assertEquals("11/18 23:59", hm(RecordTimeline.dropTime(listOf(at(2026, 11, 18, 23, 30)), 1, at(2026, 11, 18, 9, 0), day, zone)))
        // 빈 날: 시각 그대로
        assertEquals("11/18 07:45", hm(RecordTimeline.dropTime(emptyList(), 0, at(2026, 11, 25, 7, 45), day, zone)))
        // 10분 단위가 사이를 벗어나면 분 단위: 10:00~10:03 → 10:01
        assertEquals("11/18 10:01", hm(RecordTimeline.dropTime(listOf(at(2026, 11, 18, 10, 0), at(2026, 11, 18, 10, 3)), 1, at(2026, 11, 18, 20, 0), day, zone)))
    }

    @Test
    fun fieldsAndLinksInWrittenOrder() {
        val shirt = GraphBlock("shirt", "옷", "셔츠")
        val b = GraphBlock(
            "o", "착장", "출근", parentId = "p",
            wire = listOf(
                GraphWire.parentField("주", GraphBlock("p", "주", "11월 3주")),
                GraphWire.field("날씨", "text", "맑음"),
                GraphWire.linkField("옷", listOf(shirt), ""),
                GraphWire.field("만족", "check", true),
                GraphWire.field("메모", "text", ""),
                GraphWire.field("점수", "score", 4),
                GraphWire.linkField("신발", emptyList(), "운동화"),
            ),
        )
        val (fields, links) = RecordTimeline.details(b)
        assertEquals(listOf("날씨" to "맑음", "만족" to "✓", "점수" to "4 / 5"), fields)
        assertEquals(listOf("셔츠" to "shirt", "운동화" to null), links)
    }

    @Test
    fun newestFirstPutsRecentOnTop() {
        val now = at(2026, 11, 17, 9, 0)
        val list = listOf(
            g("a", at(2026, 11, 18, 14, 30)),
            g("b", at(2026, 11, 18, 10, 0)),
            g("c", at(2026, 11, 20, 9, 5)),
        )
        val shape = RecordTimeline.lines(list, zone, now, newestFirst = true).map {
            when (it) {
                is RecordTimeline.Day -> "[${it.label}]"
                is RecordTimeline.Item -> "${it.group.id} ${it.time}"
            }
        }
        assertEquals(listOf("[11월 20일 금]", "c 09:05", "[11월 18일 수]", "a 14:30", "b 10:00"), shape)
    }

    @Test
    fun relativeDays() {
        val today = LocalDate.of(2026, 11, 17)
        assertEquals("11월 17일 화", RecordTimeline.dayLabel(today, today))
        val now = at(2026, 11, 17, 9, 0)
        val lines = RecordTimeline.lines(listOf(g("x", at(2026, 11, 17, 20, 0)), g("y", at(2026, 11, 16, 20, 0))), zone, now)
        assertEquals(listOf("어제", "오늘"), lines.filterIsInstance<RecordTimeline.Day>().map { it.rel })
    }
}
