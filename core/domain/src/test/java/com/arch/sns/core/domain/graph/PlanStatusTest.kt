package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanStatusTest {

    @Test
    fun parseAndWire() {
        assertEquals(PlanStatus.Planned, PlanStatus.parse("planned"))
        assertEquals(PlanStatus.Held, PlanStatus.parse("held"))
        assertEquals(PlanStatus.Done, PlanStatus.parse("done"))
        assertEquals(null, PlanStatus.parse("todo"))
        assertEquals("planned", PlanStatus.Planned.wire)
        assertEquals("", PlanStatus.Done.label)
        assertEquals("예정", PlanStatus.Planned.label)
        assertEquals("보류", PlanStatus.Held.label)
    }

    @Test
    fun infersFromWhenWhenUnset() {
        val now = 1_000_000L
        val future = GraphBlock("a", "맛집", "빈대떡", createdAt = now + 10)
        val past = GraphBlock("b", "맛집", "빈대떡", createdAt = now - 10)
        assertEquals(PlanStatus.Planned, PlanStatus.of(future, now))
        assertEquals(PlanStatus.Done, PlanStatus.of(past, now))
        assertEquals(PlanStatus.Held, PlanStatus.of(past.copy(planStatus = PlanStatus.Held), now))
    }

    @Test
    fun cyclesPlannedDoneHeld() {
        assertEquals(PlanStatus.Done, PlanStatus.next(PlanStatus.Planned))
        assertEquals(PlanStatus.Held, PlanStatus.next(PlanStatus.Done))
        assertEquals(PlanStatus.Planned, PlanStatus.next(PlanStatus.Held))
    }

    @Test
    fun subtitleIsIndependentOfStatus() {
        assertEquals("예약 확인", RecordSubtitle.clean("  예약 확인  "))
        assertEquals(null, RecordSubtitle.clean("   "))
        val long = "가나다라마바사아자"
        assertEquals("가나다라마바사아", RecordSubtitle.listOf(GraphBlock("a", "맛집", "빈대떡", subtitle = long)))
        assertEquals(null, RecordSubtitle.listOf(GraphBlock("b", "맛집", "빈대떡")))
    }

    @Test
    fun whenRangeAllowsYearAhead() {
        val now = DateLike.utc(2026, 11, 11)
        assertTrue(PlanWhen.ok(now + 30 * PlanWhen.DAY_MS, now))
        assertTrue(PlanWhen.ok(now + PlanWhen.MAX_AHEAD_MS, now))
        assertFalse(PlanWhen.ok(now + PlanWhen.MAX_AHEAD_MS + 1, now))
        assertFalse(PlanWhen.ok(PlanWhen.MIN_MS - 1, now))
    }
}

private object DateLike {
    fun utc(y: Int, m: Int, d: Int): Long =
        java.time.LocalDate.of(y, m, d).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
}
