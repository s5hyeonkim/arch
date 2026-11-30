package com.arch.sns.core.domain.graph

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordCalendarTest {
    private val zone = ZoneId.of("Asia/Seoul")
    private val now = at(2026, 11, 23, 9, 0)
    private fun at(y: Int, m: Int, d: Int, h: Int = 7, min: Int = 0) = ZonedDateTime.of(y, m, d, h, min, 0, 0, zone).toInstant().toEpochMilli()
    /** [period] `2026/11/13~11/15`는 이제 기록의 기간(시작=언제, 끝=endAt, 2026-11-30). 끝 시각은 시작과 같게. */
    private fun b(id: String, t: Long, period: String? = null) = GraphBlock(
        id, "달리기", id, createdAt = t,
        endAt = period?.let { p ->
            val start = java.time.Instant.ofEpochMilli(t).atZone(zone)
            val e = p.substringAfter('~').split('/').map { it.toInt() }
            val (y, m, d) = if (e.size == 3) Triple(e[0], e[1], e[2]) else Triple(start.year, e[0], e[1])
            ZonedDateTime.of(y, m, d, start.hour, start.minute, 0, 0, zone).toInstant().toEpochMilli()
        },
    )
    private fun g(vararg bs: GraphBlock) = RecordPath.Group(bs.toList(), bs.last().createdAt)

    @Test fun weeksCoverTheMonthFromSunday() {
        val w = RecordCalendar.weeks(YearMonth.of(2026, 11))
        assertEquals(5, w.size)
        assertEquals(LocalDate.of(2026, 11, 1), w[0][0])
        assertEquals(LocalDate.of(2026, 12, 5), w[4][6])
        // 2026년 2월은 일요일 시작, 4주.
        assertEquals(4, RecordCalendar.weeks(YearMonth.of(2026, 2)).size)
    }

    @Test fun everyInstanceIsAnEntryAndPeriodsSpan() {
        val run = g(b("r1", at(2026, 11, 2)), b("r2", at(2026, 11, 4, 7, 10)))
        val trip = g(b("t", at(2026, 11, 13, 9), "2026/11/13~11/15"))
        val e = RecordCalendar.entries(listOf(run, trip), zone, now)
        assertEquals(3, e.size)
        val t = e.first { it.block.id == "t" }
        assertTrue(t.period)
        assertEquals(3, t.days)
        assertEquals("07:10", e.first { it.block.id == "r2" }.time)
    }

    @Test fun lanesStackAndOverflow() {
        val list = listOf(
            g(b("trip", at(2026, 11, 13, 9), "2026/11/13~2026/11/15")),
            g(b("10k", at(2026, 11, 14, 6, 40))),
            g(b("shoe", at(2026, 11, 14, 15, 20))),
            g(b("gel", at(2026, 11, 14, 15, 40))),
        )
        val e = RecordCalendar.entries(list, zone, now)
        val week = RecordCalendar.month(YearMonth.of(2026, 11), e, lanes = 3)[1] // 8–14일
        // 기간은 13–14(이 주의 금·토)로 잘리고 맨 위 줄.
        val trip = week.segs.first { it.entry.block.id == "trip" }
        assertEquals(5, trip.col)
        assertEquals(2, trip.span)
        assertEquals(0, trip.lane)
        // 14일(토, 칸 6): 넷이라 셋을 넘음 → 기간 + 10k 두 줄, 마지막 줄은 `+2`(shoe, gel).
        assertEquals(mapOf(6 to 2), week.more)
        assertEquals(listOf("trip", "10k"), week.segs.filter { it.col + it.span > 6 }.map { it.entry.block.id })
        // 다음 주에 15일 한 칸이 이어진다.
        val next = RecordCalendar.month(YearMonth.of(2026, 11), e, lanes = 3)[2]
        assertEquals(1, next.segs.first { it.entry.block.id == "trip" }.span)
    }

    @Test fun threeOrFewerAreShownAsIs() {
        val list = listOf(
            g(b("a", at(2026, 11, 20, 7))), g(b("b", at(2026, 11, 20, 8))), g(b("c", at(2026, 11, 20, 9))),
        )
        val week = RecordCalendar.month(YearMonth.of(2026, 11), RecordCalendar.entries(list, zone, now), lanes = 3)[2]
        assertEquals(3, week.segs.size)
        assertTrue(week.more.isEmpty())
    }

    @Test fun onDayIncludesPeriodsSortedByTime() {
        val list = listOf(
            g(b("trip", at(2026, 11, 13, 9), "2026/11/13~11/15")),
            g(b("10k", at(2026, 11, 14, 6, 40))),
        )
        val e = RecordCalendar.entries(list, zone, now)
        assertEquals(listOf("10k", "trip"), RecordCalendar.onDay(e, LocalDate.of(2026, 11, 14)).map { it.block.id })
        assertFalse(RecordCalendar.onDay(e, LocalDate.of(2026, 11, 16)).any())
    }

    @Test fun moveKeepsTimeAndNewAtPicksSensibleTime() {
        val moved = RecordCalendar.moveTo(at(2026, 11, 25, 7, 0), LocalDate.of(2026, 11, 26), zone)
        assertEquals(at(2026, 11, 26, 7, 0), moved)
        val e = RecordCalendar.entries(listOf(g(b("x", at(2026, 11, 20, 7, 10)))), zone, now)
        assertEquals(at(2026, 11, 20, 8, 10), RecordCalendar.newAt(LocalDate.of(2026, 11, 20), e, zone, now))
        assertEquals(at(2026, 11, 21, 9, 0), RecordCalendar.newAt(LocalDate.of(2026, 11, 21), e, zone, now))
        assertEquals(now, RecordCalendar.newAt(LocalDate.of(2026, 11, 23), e, zone, now))
    }

    @Test fun labels() {
        assertEquals("2026년 11월", RecordCalendar.monthLabel(YearMonth.of(2026, 11)))
        assertEquals("11월 20일 금", RecordCalendar.dayLabel(LocalDate.of(2026, 11, 20)))
        assertEquals("14 토요일", RecordCalendar.pageTitle(LocalDate.of(2026, 11, 14)))
    }

    @Test fun periodDayLabelCountsFromStart() {
        val e = RecordCalendar.entries(listOf(g(b("t", at(2026, 11, 13, 9), "2026/11/13~11/15"))), zone, now).first()
        assertEquals("t 1일째", RecordCalendar.periodDayLabel(e, LocalDate.of(2026, 11, 13)))
        assertEquals("t 2일째", RecordCalendar.periodDayLabel(e, LocalDate.of(2026, 11, 14)))
        assertEquals(null, RecordCalendar.periodDayLabel(e, LocalDate.of(2026, 11, 16)))
    }
}
