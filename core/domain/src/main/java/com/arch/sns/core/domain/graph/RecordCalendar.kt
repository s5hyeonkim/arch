package com.arch.sns.core.domain.graph

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * 달력으로 보기(2026-11-23·24, 명세 "달력으로 보기").
 * 화면이 넘기는 묶음은 타임라인과 같이 **잎만**(하위 없는 기록, 회차마다).
 * **기간 항목**이 있으면 그 기간을 여러 날 막대로. 화면은 그리기만 한다.
 */
object RecordCalendar {
    /** 달력에 놓일 회차 하나. [start]~[end](하루면 같음), [period]면 기간 막대, [time]은 `07:10`. */
    data class Entry(
        val group: RecordPath.Group,
        val block: GraphBlock,
        val start: LocalDate,
        val end: LocalDate,
        val period: Boolean,
        val time: String,
        val status: PlanStatus,
    ) {
        val days: Int get() = (java.time.temporal.ChronoUnit.DAYS.between(start, end) + 1).toInt()
        fun covers(d: LocalDate): Boolean = !d.isBefore(start) && !d.isAfter(end)
    }

    /** 한 주 안의 막대·점 하나: [col] 시작 칸(0..6), [span] 칸 수, [lane] 줄(0부터). */
    data class Seg(val entry: Entry, val col: Int, val span: Int, val lane: Int)

    /** 한 주: 7일, 줄에 놓인 것, 넘친 개수(칸 → 개수). */
    data class Week(val days: List<LocalDate>, val segs: List<Seg>, val more: Map<Int, Int>)

    /** 그달이 걸친 주들(앞뒤 달 날짜 포함). 주는 [weekStart]부터(기본 일요일). */
    fun weeks(month: YearMonth, weekStart: DayOfWeek = DayOfWeek.SUNDAY): List<List<LocalDate>> {
        val first = month.atDay(1)
        val back = (first.dayOfWeek.value - weekStart.value + 7) % 7
        var d = first.minusDays(back.toLong())
        val last = month.atEndOfMonth()
        val out = ArrayList<List<LocalDate>>()
        while (!d.isAfter(last)) {
            out += (0 until 7).map { d.plusDays(it.toLong()) }
            d = d.plusDays(7)
        }
        return out
    }

    /**
     * 묶음들의 회차마다 한 칸. 기록의 **기간**(2026-11-30: 시작 [GraphBlock.createdAt]~끝 [GraphBlock.endAt])이
     * 여러 날이면 막대, 아니면 시작 날짜. 기간 자료형 항목은 달력 자리에 쓰지 않는다(값일 뿐).
     */
    fun entries(groups: List<RecordPath.Group>, zone: ZoneId = ZoneId.systemDefault(), now: Long = System.currentTimeMillis()): List<Entry> =
        groups.flatMap { g ->
            g.instances.map { b ->
                val at = Instant.ofEpochMilli(b.createdAt).atZone(zone)
                val range = periodOf(b, zone)
                Entry(
                    group = g,
                    block = b,
                    start = range?.first ?: at.toLocalDate(),
                    end = range?.second ?: at.toLocalDate(),
                    period = range != null,
                    time = "%02d:%02d".format(at.hour, at.minute),
                    status = PlanStatus.of(b, now),
                )
            }
        }

    /** 기록의 기간(시작 날, 끝 날). 끝이 없거나 같은 날이면 null(하루). */
    fun periodOf(b: GraphBlock, zone: ZoneId = ZoneId.systemDefault()): Pair<LocalDate, LocalDate>? {
        val end = b.endAt ?: return null
        val s = Instant.ofEpochMilli(b.createdAt).atZone(zone).toLocalDate()
        val e = Instant.ofEpochMilli(end).atZone(zone).toLocalDate()
        return if (e > s) s to e else null
    }

    /**
     * 한 주에 줄 쌓기: 먼저 시작한 것, 긴 것, 이른 시각 순으로 위 줄부터. [lanes] 줄을 넘으면 그날 [Week.more]에 세고,
     * 그날 마지막 줄은 `+N`이 들어가게 비운다(하루에 [lanes]개까지만 그대로 보임).
     */
    fun week(days: List<LocalDate>, entries: List<Entry>, lanes: Int): Week {
        val ws = days.first()
        val we = days.last()
        val inWeek = entries.filter { !it.end.isBefore(ws) && !it.start.isAfter(we) }
            .sortedWith(compareBy<Entry>({ it.start }, { -it.days }, { it.time }, { it.block.id }))
        val used = Array(lanes) { BooleanArray(7) }
        val segs = ArrayList<Seg>()
        val more = HashMap<Int, Int>()
        for (e in inWeek) {
            val s = days.indexOfFirst { !it.isBefore(e.start) }.coerceAtLeast(0)
            val t = days.indexOfLast { !it.isAfter(e.end) }.coerceAtMost(6)
            val lane = (0 until lanes).firstOrNull { l -> (s..t).none { used[l][it] } }
            if (lane == null) {
                for (c in s..t) more[c] = (more[c] ?: 0) + 1
                continue
            }
            for (c in s..t) used[lane][c] = true
            segs += Seg(e, s, t - s + 1, lane)
        }
        // 하루에 [lanes]개를 넘으면 줄임(2026-11-23): 그날 마지막 줄을 `+N` 자리로 비운다(그 줄 하루 기록은 빼서 센다).
        if (more.isNotEmpty() && lanes > 0) {
            val last = lanes - 1
            val drop = segs.filter { it.lane == last && it.span == 1 && more.containsKey(it.col) }
            drop.forEach { more[it.col] = more.getValue(it.col) + 1 }
            segs.removeAll(drop.toSet())
        }
        return Week(days, segs, more)
    }

    /** 한 달 전체. */
    fun month(month: YearMonth, entries: List<Entry>, lanes: Int, weekStart: DayOfWeek = DayOfWeek.SUNDAY): List<Week> =
        weeks(month, weekStart).map { week(it, entries, lanes) }

    /** 그날 걸친 것(기간 포함), 시각 순. */
    fun onDay(entries: List<Entry>, date: LocalDate): List<Entry> =
        entries.filter { it.covers(date) }.sortedWith(compareBy<Entry>({ it.time }, { it.block.id }))

    /** 날짜만 바꾼 새 언제(시각은 그대로). 끌어 옮기기. */
    fun moveTo(original: Long, day: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Long {
        val t = Instant.ofEpochMilli(original).atZone(zone).toLocalTime()
        return day.atTime(t).atZone(zone).toInstant().toEpochMilli()
    }

    /** 빈 날 꾹·`+`: 그날의 새 기록 언제. 그날 다른 기록이 있으면 마지막 + 1시간, 없으면 오늘이면 지금, 아니면 9시. */
    fun newAt(day: LocalDate, others: List<Entry>, zone: ZoneId = ZoneId.systemDefault(), now: Long = System.currentTimeMillis()): Long {
        val last = others.filter { !it.period && it.start == day }.maxOfOrNull { it.block.createdAt }
        val end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 60_000L
        if (last != null) return minOf(last + 3_600_000L, end)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return if (day == today) now else day.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
    }

    private val weekNames = listOf("월", "화", "수", "목", "금", "토", "일")
    private val weekFull = listOf("월요일", "화요일", "수요일", "목요일", "금요일", "토요일", "일요일")

    /** `2026년 11월`. */
    fun monthLabel(m: YearMonth): String = "${m.year}년 ${m.monthValue}월"

    /** `11월 20일 금`. */
    fun dayLabel(d: LocalDate): String = "${d.monthValue}월 ${d.dayOfMonth}일 ${weekNames[d.dayOfWeek.value - 1]}"

    /** 다이어리 그날 한 쪽 머리: `14 토요일`. */
    fun pageTitle(d: LocalDate): String = "${d.dayOfMonth} ${weekFull[d.dayOfWeek.value - 1]}"

    /**
     * 기간 테이프 글자: `제주 러닝 여행 2일째`.
     * [day]가 [Entry] 밖이면 null.
     */
    fun periodDayLabel(e: Entry, day: LocalDate): String? {
        if (!e.period || !e.covers(day)) return null
        val n = java.time.temporal.ChronoUnit.DAYS.between(e.start, day).toInt() + 1
        return "${e.block.title} ${n}일째"
    }
}
