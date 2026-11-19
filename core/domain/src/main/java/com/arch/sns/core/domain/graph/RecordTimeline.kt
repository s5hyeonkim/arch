package com.arch.sns.core.domain.graph

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 타임라인으로 보기(2026-11-17, 명세 "타임라인으로 보기"). 길 찾기의 하위 줄을 세로 시간 줄로.
 * **언제(날짜와 시각) 순**, 날짜마다 머리 하나. 끌어서 옮기면 놓은 자리에 맞는 시각을 [dropTime]이 정한다.
 * 화면은 그리기만 한다.
 */
object RecordTimeline {
    sealed interface Line

    /** 날짜 머리. [rel]은 `오늘`·`내일`·`어제`, 그 밖은 null. */
    data class Day(val date: LocalDate, val label: String, val rel: String?) : Line

    /**
     * 기록 한 줄: 시각 `14:30`, 요약(없으면 null), 상태,
     * [fields] 항목을 적은 순서대로 (이름, 값)(체크는 `✓`·`✗`), [links] 링크 (타이틀, 이어진 기록 id 또는 null)(2026-11-17).
     * 상위·테이블 칸은 넣지 않는다. 어떤 분류든 같다(앱이 고르지 않는다).
     */
    data class Item(
        val group: RecordPath.Group,
        val time: String,
        val summary: String?,
        val status: PlanStatus,
        val fields: List<Pair<String, String>> = emptyList(),
        val links: List<Pair<String, String?>> = emptyList(),
    ) : Line

    private const val MIN = 60_000L
    private const val HOUR = 3_600_000L
    private const val STEP = 10 * MIN

    /**
     * 끌어 놓은 자리의 시각(2026-11-17). [others]는 놓은 날짜의 다른 기록 시각(오름차순), [pos]는 끼울 자리(0..size),
     * [original]은 원래 언제, [day]는 놓은 날짜.
     * 원래 시각(을 그 날짜로 옮긴 것)이 앞뒤 사이면 그대로. 아니면 두 기록 사이는 가운데(10분 단위, 안 맞으면 분 단위),
     * 맨 끝은 마지막 + 1시간(23:59까지), 맨 앞은 첫 기록 − 1시간(00:00부터).
     */
    fun dropTime(others: List<Long>, pos: Int, original: Long, day: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Long {
        val time = Instant.ofEpochMilli(original).atZone(zone).toLocalTime().withSecond(0).withNano(0)
        val keep = day.atTime(time).atZone(zone).toInstant().toEpochMilli()
        val prev = others.getOrNull(pos - 1)
        val next = others.getOrNull(pos)
        if ((prev == null || keep >= prev) && (next == null || keep <= next)) return keep
        val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - MIN
        return when {
            prev != null && next != null -> {
                val mid = prev + (next - prev) / 2
                val round = Math.round(mid.toDouble() / STEP) * STEP
                if (round > prev && round < next) round else mid / MIN * MIN
            }
            prev != null -> minOf(prev + HOUR, end).coerceAtLeast(prev)
            next != null -> maxOf(next - HOUR, start).coerceAtMost(next)
            else -> keep
        }
    }

    /** 기록의 항목과 링크(적은 순서). */
    fun details(b: GraphBlock): Pair<List<Pair<String, String>>, List<Pair<String, String?>>> {
        val fields = ArrayList<Pair<String, String>>()
        val links = ArrayList<Pair<String, String?>>()
        for (f in b.wire) {
            val key = f["key"] as? String ?: continue
            when (GraphWire.kindOf(f)) {
                "parent", "table", "" -> Unit
                "block" -> GraphWire.refsOf(f["value"]).forEach { r ->
                    val t = (r["label"] as? String)?.let(RecordTable::linkTitle)?.takeIf { it.isNotBlank() } ?: return@forEach
                    links += t to (r["blockId"] as? String)
                }
                else -> {
                    val cell = RecordTable.cellOf(f) ?: continue
                    fields += key to (cell.check?.let { if (it) "✓" else "✗" } ?: cell.text)
                }
            }
        }
        return fields to links
    }

    private val week = listOf("월", "화", "수", "목", "금", "토", "일")

    /** `11월 20일 금`, 올해가 아니면 `2027년 1월 3일 일`. */
    fun dayLabel(d: LocalDate, today: LocalDate): String {
        val md = "${d.monthValue}월 ${d.dayOfMonth}일 ${week[d.dayOfWeek.value - 1]}"
        return if (d.year == today.year) md else "${d.year}년 $md"
    }

    /**
     * [newestFirst]면 최근 날·시각이 위(처음 화면용 역순, 2026-11-17). 아니면 오래된 것부터.
     */
    fun lines(
        groups: List<RecordPath.Group>,
        zone: ZoneId = ZoneId.systemDefault(),
        now: Long = System.currentTimeMillis(),
        newestFirst: Boolean = false,
    ): List<Line> {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val out = ArrayList<Line>()
        var last: LocalDate? = null
        val ordered = if (newestFirst) groups.sortedByDescending { it.latest.createdAt } else groups.sortedBy { it.latest.createdAt }
        for (g in ordered) {
            val b = g.latest
            val at = Instant.ofEpochMilli(b.createdAt).atZone(zone)
            val d = at.toLocalDate()
            if (d != last) {
                val rel = when (d) {
                    today -> "오늘"
                    today.plusDays(1) -> "내일"
                    today.minusDays(1) -> "어제"
                    else -> null
                }
                out += Day(d, dayLabel(d, today), rel)
                last = d
            }
            val (fields, links) = details(b)
            out += Item(g, "%02d:%02d".format(at.hour, at.minute), RecordSubtitle.clean(b.subtitle), PlanStatus.of(b, now), fields, links)
        }
        return out
    }
}
