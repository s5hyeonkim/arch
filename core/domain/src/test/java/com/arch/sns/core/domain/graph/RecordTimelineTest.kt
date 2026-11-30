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
        assertEquals("11/18 12:00", hm(RecordTimeline.dropTime(others, 1, at(2026, 11, 20, 12, 0), day, zone)))
        assertEquals("11/18 12:20", hm(RecordTimeline.dropTime(others, 1, at(2026, 11, 18, 18, 0), day, zone)))
        // 맨 끝·맨 앞: 이웃 시각 ±1분(같은 시각이면 정렬이 놓은 자리를 따르지 않아서, 2026-11-24).
        assertEquals("11/18 14:31", hm(RecordTimeline.dropTime(others, 2, at(2026, 11, 18, 9, 0), day, zone)))
        assertEquals("11/18 09:59", hm(RecordTimeline.dropTime(others, 0, at(2026, 11, 18, 11, 0), day, zone)))
        assertEquals("11/18 23:31", hm(RecordTimeline.dropTime(listOf(at(2026, 11, 18, 23, 30)), 1, at(2026, 11, 18, 9, 0), day, zone)))
        assertEquals("11/18 23:59", hm(RecordTimeline.dropTime(listOf(at(2026, 11, 18, 23, 59)), 1, at(2026, 11, 18, 9, 0), day, zone)))
        // 원래 시각이 앞 이웃과 같으면 그대로 두지 않고 사이로(2026-11-24).
        assertEquals("11/18 12:20", hm(RecordTimeline.dropTime(others, 1, at(2026, 11, 18, 10, 0), day, zone)))
        assertEquals("11/18 07:45", hm(RecordTimeline.dropTime(emptyList(), 0, at(2026, 11, 25, 7, 45), day, zone)))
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

    @Test
    fun leafSlotsAllLeavesEachInstance() {
        // 서울 › 1일차 › 맛집 둘(같은 기록 회차) + 숙박 잎. 중간 일정은 안 나옴.
        val seoul = GraphBlock("seoul", "국내여행", "서울")
        val day1 = GraphBlock("d1", "일정", "1일차", parentId = "seoul", createdAt = at(2026, 11, 18, 9, 0))
        val food1 = GraphBlock("f1", "맛집", "빈대떡", parentId = "d1", createdAt = at(2026, 11, 18, 12, 0), updatedAt = at(2026, 11, 18, 12, 0))
        val food2 = GraphBlock("f2", "맛집", "빈대떡", parentId = "d1", createdAt = at(2026, 11, 18, 13, 0), updatedAt = at(2026, 11, 19, 10, 0))
        val stay = GraphBlock("h1", "숙박", "호텔", parentId = "seoul", createdAt = at(2026, 11, 18, 20, 0))
        val graph = ConnectionGraph(listOf(seoul, day1, food1, food2, stay))
        val slots = RecordTimeline.leafSlots(graph, seoul)
        assertEquals(setOf("f1", "f2", "h1"), slots.map { it.show.id }.toSet())
        val lines = RecordTimeline.lines(slots, zone, at(2026, 11, 20, 9, 0), graph = graph, within = seoul)
        val items = lines.filterIsInstance<RecordTimeline.Item>()
        assertEquals(listOf("빈대떡", "빈대떡", "호텔"), items.map { it.group.latest.title })
        assertEquals(listOf("1일차", "1일차", null), items.map { it.underPath })
        // 같은 기록 회차도 각각.
        assertEquals(listOf("f1", "f2", "h1"), items.map { it.group.id })
    }

    @Test
    fun underPathFromRootAndDeep() {
        val seoul = GraphBlock("seoul", "국내여행", "서울")
        val day1 = GraphBlock("d1", "일정", "1일차", parentId = "seoul")
        val area = GraphBlock("area", "동네", "종로", parentId = "d1")
        val deep = GraphBlock("deep", "맛집", "토속촌", parentId = "area", createdAt = 1)
        val g2 = ConnectionGraph(listOf(seoul, day1, area, deep))
        assertEquals("1일차 › 종로", RecordTimeline.underPath(g2, seoul, deep))
        assertEquals("서울 › 1일차 › 종로", RecordTimeline.underPath(g2, null, deep))
        assertEquals(null, RecordTimeline.underPath(g2, area, deep))
    }

    @Test
    fun searchLeafSlotsExpandsParents() {
        val seoul = GraphBlock("seoul", "국내여행", "서울")
        val day1 = GraphBlock("d1", "일정", "1일차", parentId = "seoul")
        val food = GraphBlock("f1", "맛집", "칼국수", parentId = "d1", createdAt = 1)
        val graph = ConnectionGraph(listOf(seoul, day1, food))
        val hit = RecordPath.groupOf(graph, day1)
        assertEquals(listOf("f1"), RecordTimeline.searchLeafSlots(graph, listOf(hit)).map { it.show.id })
    }

    @Test
    fun shortenUnderPathClipsLongTitles() {
        assertEquals("짧은", RecordTimeline.shortenUnderPath(listOf("짧은")))
        assertEquals(
            "아주긴타이틀이에요열네… › 둘째 › 셋째",
            RecordTimeline.shortenUnderPath(listOf("아주긴타이틀이에요열네자!", "둘째", "셋째")),
        )
        assertEquals(
            "첫 › … › 끝",
            RecordTimeline.shortenUnderPath(listOf("첫", "둘", "셋", "끝")),
        )
        assertEquals(
            "바로윗부모만남김요",
            RecordTimeline.shortenUnderPath(
                listOf("일이삼사오육칠팔구십일이", "일이삼사오육칠팔구십일이", "바로윗부모만남김요"),
            ),
        )
    }

    @Test
    fun nextScheduleIsEarliestFutureNotHeld() {
        val now = at(2026, 11, 18, 12, 0)
        val list = listOf(
            g("am", at(2026, 11, 18, 9, 0)), g("held", at(2026, 11, 18, 13, 0), st = PlanStatus.Held),
            g("pm", at(2026, 11, 18, 15, 0)), g("tmr", at(2026, 11, 19, 8, 0)),
        )
        for (newest in listOf(false, true)) {
            val lines = RecordTimeline.lines(list, zone, now, newestFirst = newest)
            val i = RecordTimeline.nextIndex(lines, now)
            assertEquals("pm", (lines[i] as RecordTimeline.Item).group.id)
        }
        val past = RecordTimeline.lines(listOf(g("am", at(2026, 11, 18, 9, 0))), zone, now)
        assertEquals(-1, RecordTimeline.nextIndex(past, now))
    }

    @Test
    fun periodLabels() {
        val now = at(2026, 11, 30, 9, 0)
        assertEquals("11월 14일 (토) 14:30", RecordTimeline.periodLabel(at(2026, 11, 14, 14, 30), null, zone, now))
        assertEquals("11월 14일 (토) 06:40 ~ 08:10", RecordTimeline.periodLabel(at(2026, 11, 14, 6, 40), at(2026, 11, 14, 8, 10), zone, now))
        assertEquals("11월 13일 15:00 ~ 15일 11:00", RecordTimeline.periodLabel(at(2026, 11, 13, 15, 0), at(2026, 11, 15, 11, 0), zone, now))
        assertEquals("11월 30일 15:00 ~ 12월 2일 11:00", RecordTimeline.periodLabel(at(2026, 11, 30, 15, 0), at(2026, 12, 2, 11, 0), zone, now))
        assertEquals("~ 11월 15일 11:00", RecordTimeline.untilText(at(2026, 11, 13, 15, 0), at(2026, 11, 15, 11, 0), zone))
        assertEquals("~ 08:10", RecordTimeline.untilText(at(2026, 11, 14, 6, 40), at(2026, 11, 14, 8, 10), zone))
    }
}
