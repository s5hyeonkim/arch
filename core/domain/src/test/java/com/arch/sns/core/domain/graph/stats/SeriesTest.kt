package com.arch.sns.core.domain.graph.stats

import com.arch.sns.core.domain.graph.GraphBlock
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeriesTest {
    private val z = ZoneId.of("Asia/Seoul")
    private fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).atStartOfDay(z).toInstant().toEpochMilli()

    @Test
    fun bucketUnitsAndMondayWeeks() {
        assertEquals(BucketUnit.Day, Buckets.unitFor(day(2026, 1, 1), day(2026, 1, 31)))
        assertEquals(BucketUnit.Week, Buckets.unitFor(day(2026, 1, 1), day(2026, 3, 1)))
        assertEquals(BucketUnit.Month, Buckets.unitFor(day(2026, 1, 1), day(2026, 12, 31)))
        assertEquals(BucketUnit.Quarter, Buckets.unitFor(day(2024, 1, 1), day(2026, 1, 1)))
        // 2026-11-11은 수요일 → 주는 11-09(월)부터
        val weeks = Buckets.build(day(2026, 11, 11), day(2026, 11, 20), BucketUnit.Week, z)
        assertEquals(day(2026, 11, 9), weeks[0].start)
        assertEquals(2, weeks.size)
        assertEquals(1, Buckets.indexOf(weeks, day(2026, 11, 16)))
        assertEquals(-1, Buckets.indexOf(weeks, day(2026, 12, 1)))
        val quarters = Buckets.build(day(2025, 2, 1), day(2025, 8, 1), BucketUnit.Quarter, z)
        assertEquals(listOf("25년 1분기", "25년 2분기", "25년 3분기"), quarters.map { it.label })
    }

    @Test
    fun cumulativeAndMoving() {
        assertEquals(listOf(1.0, 1.0, 4.0), Series.cumulative(listOf(1.0, null, 3.0)))
        assertEquals(listOf(2.0, 3.0, 4.0), Series.movingAverage(listOf(2.0, 4.0, null), 2).map { it })
        assertEquals(listOf<Double?>(null), Series.movingAverage(listOf(null), 3))
    }

    @Test
    fun relativeFrequencyCountsListItemsOnce() {
        val f = Series.relativeFrequency(listOf(listOf("친구", "가족"), listOf("친구", "친구"), listOf(), listOf("혼자")))
        assertEquals(listOf("친구", "가족", "혼자"), f.rows.map { it.value })
        assertEquals(4, f.mentions)
        assertEquals(50.0, f.rows[0].share, 0.001)
        assertEquals(3, f.records)
        assertFalse(f.usePercent) // 5개 미만이면 횟수
        assertTrue(Series.relativeFrequency(List(5) { listOf("a") }).usePercent)
    }

    @Test
    fun frequencyLinesBreakOnEmptyBuckets() {
        val b = Buckets.build(day(2026, 1, 1), day(2026, 3, 31), BucketUnit.Month, z)
        val pts = listOf(
            day(2026, 1, 3) to listOf("친구"), day(2026, 1, 9) to listOf("혼자"),
            day(2026, 3, 2) to listOf("혼자"), day(2026, 3, 5) to listOf("혼자", "친구"),
            day(2026, 3, 9) to listOf("가족"), day(2026, 3, 9) to listOf("직장"), day(2026, 3, 9) to listOf("연인"),
        )
        val lines = Series.frequencyLines(pts, b, top = 4)
        assertEquals(listOf("혼자", "친구", "가족", "연인", "그 밖"), lines.names)
        assertEquals(50.0, lines.values[0][0]!!, 0.001) // 1월 혼자 1/2
        assertEquals(null, lines.values[0][1]) // 2월 기록 없음 → 끊김
        assertEquals(listOf(false, false, false), lines.thin)
        val counts = Series.frequencyLines(pts, b, top = 4, percent = false)
        assertEquals(2.0, counts.values[0][2]!!, 0.001)
    }

    @Test
    fun cumulativeBarsNeverShrink() {
        val b = Buckets.build(day(2026, 1, 1), day(2026, 3, 31), BucketUnit.Month, z)
        val pts = listOf(day(2026, 1, 3) to listOf("라테"), day(2026, 3, 3) to listOf("아이스티"), day(2026, 3, 4) to listOf("라테"))
        val cum = Series.frequencyBars(pts, b, cumulative = true)
        assertEquals(listOf("라테", "아이스티"), cum.names)
        assertEquals(listOf(listOf(1, 0), listOf(1, 0), listOf(2, 1)), cum.bars)
        assertEquals(listOf(1, 1, 3), cum.totals)
        val per = Series.frequencyBars(pts, b, cumulative = false)
        assertEquals(listOf(listOf(1, 0), listOf(0, 0), listOf(1, 1)), per.bars)
    }

    @Test
    fun scoreDistribution() {
        val five = Series.distribution(listOf(5.0, 4.5, 4.0, 1.0, 0.0), 5)
        assertEquals(listOf("1점", "2점", "3점", "4점", "5점"), five.map { it.label })
        assertEquals(listOf(2, 0, 0, 2, 1), five.map { it.count })
        val ten = Series.distribution(listOf(10.0, 9.0, 3.0), 10)
        assertEquals(listOf("0~2", "2~4", "4~6", "6~8", "8~10"), ten.map { it.label })
        assertEquals(listOf(0, 1, 0, 0, 2), ten.map { it.count })
        assertEquals(5, Series.distribution(listOf(100.0), 100).size)
    }

    @Test
    fun listSizesSkipEmpty() {
        val s = Series.listSizes(listOf("크루아상" to listOf("밀가루", "버터", "설탕", "", "우유"), "쿠키" to listOf("밀가루", "버터"), "빵" to emptyList(), "케이크" to null))!!
        assertEquals(listOf(4, 2), s.sizes)
        assertEquals(3.0, s.average, 0.001)
        assertEquals("크루아상", s.maxTitle)
        assertEquals(null, Series.listSizes(listOf("a" to null)))
    }

    @Test
    fun periodDaysAndNights() {
        val p = Series.periodDays("2025/04/03~2025/04/05", z)!!
        assertEquals(3, p.days); assertEquals(2, p.nights)
        assertEquals(3, Series.periodDays("2025/04/03~04/05", z)!!.days)
        assertEquals(3, Series.periodDays("2025/04/03~5", z)!!.days)
        assertEquals(1, Series.periodDays("2025/04/03", z)!!.days)
        assertEquals(0, Series.periodDays("2025/04/03", z)!!.nights)
        assertEquals(null, Series.periodDays("2025/04/05~04/03", z))
        assertEquals(null, Series.periodDays("어제", z))
    }

    @Test
    fun statValuesFromWire() {
        fun f(key: String, kind: String, value: Any?, extra: Map<String, Any?> = emptyMap()) =
            mapOf("key" to key, "type" to (mapOf("kind" to kind) + extra), "value" to value)
        val b = GraphBlock("x", "위스키", "라프로익 10", wire = listOf(
            f("위스키", "parent", mapOf("blockId" to "w")),
            f("가격", "money", 68000.0, mapOf("code" to "KRW")),
            f("NCF", "check", false), f("노즈", "items", listOf("피트", " ", "요오드")), f("캐스크", "text", "버번"),
            f("일정", "date", "2025/04/03~04/05"),
        ))
        val fields = StatValues.fields(listOf(b))
        assertEquals(listOf("가격", "NCF", "노즈", "캐스크", "일정"), fields.map { it.key })
        assertEquals("KRW", fields[0].unit)
        assertEquals(68000.0, StatValues.number(b, fields[0])!!, 0.001)
        assertEquals(listOf("아니요"), StatValues.values(b, fields[1]))
        assertEquals(listOf("피트", "요오드"), StatValues.values(b, fields[2]))
        assertEquals(listOf("버번"), StatValues.values(b, fields[3]))
        assertEquals(null, StatValues.list(b, fields[3]))
        assertEquals("2025/04/03~04/05", StatValues.period(b, fields[4]))
    }
}
