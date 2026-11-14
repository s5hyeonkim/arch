package com.arch.sns.core.domain.graph.stats

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** 시간 구간 단위(계획 문서: 1개월 이하 일, 3개월 이하 주, 1년 이하 월, 그보다 길면 분기). 주는 월요일 시작. */
enum class BucketUnit { Day, Week, Month, Quarter }

/** 구간 하나: [start] 이상 [end] 미만(밀리초). [label]은 축 글자. */
data class Bucket(val start: Long, val end: Long, val label: String)

object Buckets {
    fun unitFor(from: Long, to: Long): BucketUnit {
        val days = (to - from) / 86_400_000L
        return when {
            days <= 31 -> BucketUnit.Day
            days <= 92 -> BucketUnit.Week
            days <= 366 -> BucketUnit.Month
            else -> BucketUnit.Quarter
        }
    }

    private fun startOf(d: LocalDate, unit: BucketUnit): LocalDate = when (unit) {
        BucketUnit.Day -> d
        BucketUnit.Week -> d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        BucketUnit.Month -> d.withDayOfMonth(1)
        BucketUnit.Quarter -> LocalDate.of(d.year, ((d.monthValue - 1) / 3) * 3 + 1, 1)
    }

    private fun next(d: LocalDate, unit: BucketUnit): LocalDate = when (unit) {
        BucketUnit.Day -> d.plusDays(1)
        BucketUnit.Week -> d.plusWeeks(1)
        BucketUnit.Month -> d.plusMonths(1)
        BucketUnit.Quarter -> d.plusMonths(3)
    }

    private fun label(d: LocalDate, unit: BucketUnit): String = when (unit) {
        BucketUnit.Day -> "${d.monthValue}/${d.dayOfMonth}"
        BucketUnit.Week -> "${d.monthValue}/${d.dayOfMonth}주"
        BucketUnit.Month -> if (d.monthValue == 1) "${d.year}.1" else "${d.monthValue}월"
        BucketUnit.Quarter -> "${d.year % 100}년 ${(d.monthValue - 1) / 3 + 1}분기"
    }

    /** [from]~[to]를 덮는 구간들(빈 구간 포함). 200개를 넘으면 단위를 키운다. */
    fun build(from: Long, to: Long, unit: BucketUnit = unitFor(from, to), zone: ZoneId = ZoneId.systemDefault()): List<Bucket> {
        val first = startOf(Instant.ofEpochMilli(from).atZone(zone).toLocalDate(), unit)
        val last = Instant.ofEpochMilli(maxOf(from, to)).atZone(zone).toLocalDate()
        val out = mutableListOf<Bucket>()
        var d = first
        while (!d.isAfter(last)) {
            val n = next(d, unit)
            out += Bucket(d.atStartOfDay(zone).toInstant().toEpochMilli(), n.atStartOfDay(zone).toInstant().toEpochMilli(), label(d, unit))
            d = n
            if (out.size > 200) return build(from, to, BucketUnit.values()[minOf(unit.ordinal + 1, BucketUnit.Quarter.ordinal)], zone)
        }
        return out
    }

    /** 시각이 든 구간 번호. 밖이면 -1. */
    fun indexOf(buckets: List<Bucket>, t: Long): Int {
        var lo = 0
        var hi = buckets.size - 1
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            val b = buckets[mid]
            when {
                t < b.start -> hi = mid - 1
                t >= b.end -> lo = mid + 1
                else -> return mid
            }
        }
        return -1
    }
}
