package com.arch.sns.core.domain.graph

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 타임라인으로 보기(2026-11-17, 명세 "타임라인으로 보기"). 길 찾기의 하위 줄을 세로 시간 줄로.
 * **언제(날짜와 시각) 순**, 날짜마다 머리 하나. 끌어서 옮기면 놓은 자리에 맞는 시각을 [dropTime]이 정한다.
 * **잎만**(하위 없는 기록). 같은 기록 회차도 **각각 한 줄**(2026-11-23).
 * 화면은 그리기만 한다.
 */
object RecordTimeline {
    sealed interface Line

    /** 날짜 머리. [rel]은 `오늘`·`내일`·`어제`, 그 밖은 null. */
    data class Day(val date: LocalDate, val label: String, val rel: String?) : Line

    /**
     * 타임라인 한 칸. [show]는 화면에 그릴 잎(회차 하나).
     * [branch]는 `›`로 들어갈 묶음(잎과 같음 — 잎은 하위가 없어 `›` 없음).
     */
    data class Slot(val branch: RecordPath.Group, val show: RecordPath.Group) {
        val viaChild: Boolean get() = branch.key != show.key
    }

    /**
     * 기록 한 줄: 시각 `14:30`, 요약(없으면 null), 상태,
     * [fields] 항목을 적은 순서대로 (이름, 값)(체크는 `✓`·`✗`), [links] 링크 (타이틀, 이어진 기록 id 또는 null)(2026-11-17).
     * 상위·테이블 칸은 넣지 않는다. 어떤 분류든 같다(앱이 고르지 않는다).
     * [underPath]이 있으면 지금 화면~잎의 바로 윗부모 타이틀을 ` › `로 이은 줄(2026-11-22·23).
     * [enter]는 `›`로 들어갈 묶음(잎).
     */
    data class Item(
        val group: RecordPath.Group,
        val time: String,
        val summary: String?,
        val status: PlanStatus,
        val fields: List<Pair<String, String>> = emptyList(),
        val links: List<Pair<String, String?>> = emptyList(),
        val underPath: String? = null,
        val enter: RecordPath.Group = group,
        /** 기간 끝(2026-11-30): 같은 날이면 `~ 08:10`, 다른 날이면 `~ 11월 15일 11:00`. 한때면 null. */
        val until: String? = null,
    ) : Line

    private const val MIN = 60_000L
    private const val STEP = 10 * MIN

    /**
     * 끌어 놓은 자리의 시각(2026-11-17·23). [others]는 놓은 날짜의 다른 기록 시각(오름차순), [pos]는 끼울 자리(0..size),
     * [original]은 원래 언제, [day]는 놓은 날짜.
     * 원래 시각(을 그 날짜로 옮긴 것)이 앞뒤 사이면 그대로. 아니면 두 기록 사이는 가운데(10분 단위, 안 맞으면 분 단위),
     * 맨 끝·맨 앞은 **이웃 시각 ±1분**(2026-11-24: 같은 시각이면 정렬이 원래 순서로 돌아가 놓은 자리가 아니라
     * 그 시각 맨 뒤로 가던 문제. 그날 00:00~23:59 안). ±1시간은 쓰지 않음.
     * 원래 시각이 이웃과 **같으면** 그대로 두지 않는다(같은 이유).
     */
    fun dropTime(others: List<Long>, pos: Int, original: Long, day: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Long {
        val time = Instant.ofEpochMilli(original).atZone(zone).toLocalTime().withSecond(0).withNano(0)
        val keep = day.atTime(time).atZone(zone).toInstant().toEpochMilli()
        val prev = others.getOrNull(pos - 1)
        val next = others.getOrNull(pos)
        if ((prev == null || keep > prev) && (next == null || keep < next)) return keep
        val dayStart = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - MIN
        return when {
            prev != null && next != null -> {
                val mid = prev + (next - prev) / 2
                val round = Math.round(mid.toDouble() / STEP) * STEP
                when {
                    round > prev && round < next -> round
                    mid / MIN * MIN > prev -> mid / MIN * MIN
                    else -> mid
                }
            }
            prev != null -> minOf(prev + MIN, dayEnd).coerceAtLeast(prev)
            next != null -> maxOf(next - MIN, dayStart).coerceAtMost(next)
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

    /**
     * 다음 일정(2026-11-30): [now] 뒤(같은 분 포함) 기록 중 가장 이른 것의 [lines] 번호. 보류는 뺀다. 없으면 -1.
     * 최근순·오래된순 어느 쪽이든 시각으로 고른다.
     */
    fun nextIndex(lines: List<Line>, now: Long): Int {
        val from = now / 60_000 * 60_000
        var best = -1
        var bestAt = Long.MAX_VALUE
        lines.forEachIndexed { i, l ->
            if (l is Item && l.status != PlanStatus.Held) {
                val at = l.group.latest.createdAt
                if (at >= from && at < bestAt) { best = i; bestAt = at }
            }
        }
        return best
    }

    /** 기간 끝 글자: 같은 날 `~ 08:10`, 다른 날 `~ 11월 15일 11:00`, 다른 해 `~ 2027년 1월 2일 11:00`. */
    fun untilText(start: Long, end: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val s = Instant.ofEpochMilli(start).atZone(zone)
        val e = Instant.ofEpochMilli(end).atZone(zone)
        val hm = "%02d:%02d".format(e.hour, e.minute)
        return when {
            s.toLocalDate() == e.toLocalDate() -> "~ $hm"
            s.year == e.year -> "~ ${e.monthValue}월 ${e.dayOfMonth}일 $hm"
            else -> "~ ${e.year}년 ${e.monthValue}월 ${e.dayOfMonth}일 $hm"
        }
    }

    /**
     * 기간 한 줄(2026-11-30, 편집의 `기간` 줄). 한때 `11월 14일 (토) 14:30`, 같은 날 `11월 14일 (토) 06:40 ~ 08:10`,
     * 같은 달 `11월 13일 15:00 ~ 15일 11:00`, 그 밖 `11월 30일 15:00 ~ 12월 2일 11:00`. 올해가 아니면 앞에 연도.
     */
    fun periodLabel(start: Long, end: Long?, zone: ZoneId = ZoneId.systemDefault(), now: Long = System.currentTimeMillis()): String {
        val s = Instant.ofEpochMilli(start).atZone(zone)
        val year = Instant.ofEpochMilli(now).atZone(zone).year
        fun hm(t: java.time.ZonedDateTime) = "%02d:%02d".format(t.hour, t.minute)
        val y = if (s.year != year) "${s.year}년 " else ""
        val head = "$y${s.monthValue}월 ${s.dayOfMonth}일"
        if (end == null || end <= start) return "$head (${week[s.dayOfWeek.value - 1]}) ${hm(s)}"
        val e = Instant.ofEpochMilli(end).atZone(zone)
        return when {
            s.toLocalDate() == e.toLocalDate() -> "$head (${week[s.dayOfWeek.value - 1]}) ${hm(s)} ~ ${hm(e)}"
            s.year == e.year && s.monthValue == e.monthValue -> "$head ${hm(s)} ~ ${e.dayOfMonth}일 ${hm(e)}"
            s.year == e.year -> "$head ${hm(s)} ~ ${e.monthValue}월 ${e.dayOfMonth}일 ${hm(e)}"
            else -> "$head ${hm(s)} ~ ${e.year}년 ${e.monthValue}월 ${e.dayOfMonth}일 ${hm(e)}"
        }
    }

    private val week = listOf("월", "화", "수", "목", "금", "토", "일")

    /** `11월 20일 금`, 올해가 아니면 `2027년 1월 3일 일`. */
    fun dayLabel(d: LocalDate, today: LocalDate): String {
        val md = "${d.monthValue}월 ${d.dayOfMonth}일 ${week[d.dayOfWeek.value - 1]}"
        return if (d.year == today.year) md else "${d.year}년 $md"
    }

    private fun isLeaf(graph: ConnectionGraph, b: GraphBlock): Boolean =
        graph.children[b.id].isNullOrEmpty()

    private fun slotOf(leaf: GraphBlock): Slot {
        val g = RecordPath.Group(listOf(leaf), maxOf(leaf.updatedAt, leaf.createdAt))
        return Slot(g, g)
    }

    /**
     * [within] 아래(없으면 전체) **잎**만(2026-11-23). 같은 기록 회차도 각각 한 칸.
     * [within]과 같은 기록 묶음은 목록에서 뺀다(지금 보고 있는 기록).
     */
    fun leafSlots(graph: ConnectionGraph, within: GraphBlock?): List<Slot> {
        val exclude = within?.let { RecordPath.groupOf(graph, it).instances.map { i -> i.id }.toSet() }.orEmpty()
        val pool = if (within == null) graph.blocks
        else RecordPath.subtree(graph, within, allInstances = true)
        return pool.asSequence()
            .filter { it.id !in exclude && isLeaf(graph, it) }
            .map(::slotOf)
            .toList()
    }

    /**
     * 찾기 결과 묶음에서 잎만(2026-11-23). 맞은 게 중간 기록이면 그 아래 잎으로 펼친다.
     * 같은 기록 회차도 각각.
     */
    fun searchLeafSlots(graph: ConnectionGraph, hits: List<RecordPath.Group>): List<Slot> {
        val seen = linkedSetOf<String>()
        val out = ArrayList<Slot>()
        for (hit in hits) {
            for (inst in hit.instances) {
                val leaves = if (isLeaf(graph, inst)) listOf(inst)
                else RecordPath.subtree(graph, inst, allInstances = false).filter { isLeaf(graph, it) }
                for (leaf in leaves) {
                    if (!seen.add(leaf.id)) continue
                    out += slotOf(leaf)
                }
            }
        }
        return out
    }

    /**
     * 잎의 경로 줄: [within] 다음부터 **바로 윗부모**까지(잎·within은 빼기).
     * within이 없(처음 화면)으면 맨 위부터 윗부모까지. 직속 잎이면 null.
     */
    fun underPath(graph: ConnectionGraph, within: GraphBlock?, leaf: GraphBlock): String? {
        val parent = graph.parentOf(leaf) ?: return null
        if (within != null && graph.repOf(parent.id) == graph.repOf(within.id)) return null
        val chain = RecordPath.path(graph, parent)
        val parts = if (within == null) {
            chain.map { it.title }
        } else {
            val wr = graph.repOf(within.id)
            val from = chain.indexOfFirst { graph.repOf(it.id) == wr }
            when {
                from < 0 -> chain.map { it.title }
                from >= chain.lastIndex -> emptyList()
                else -> chain.subList(from + 1, chain.size).map { it.title }
            }
        }.filter { it.isNotBlank() }
        return shortenUnderPath(parts)
    }

    /**
     * 경로 글자 방어(2026-11-22): 칸마다 12자, 칸 3개까지(넘으면 `첫 › … › 끝`), 전체가 길면 바로 윗부모만.
     */
    fun shortenUnderPath(
        parts: List<String>,
        maxSeg: Int = 12,
        maxParts: Int = 3,
        maxTotal: Int = 36,
    ): String? {
        if (parts.isEmpty()) return null
        fun clip(s: String) = if (s.length <= maxSeg) s else s.take(maxSeg - 1) + "…"
        val clipped = parts.map(::clip)
        val joined = when {
            clipped.size <= maxParts -> clipped.joinToString(" › ")
            else -> "${clipped.first()} › … › ${clipped.last()}"
        }
        return when {
            joined.length <= maxTotal -> joined
            else -> clipped.last()
        }
    }

    /**
     * [newestFirst]면 최근 날·시각이 위(타임라인 기본 역순, 2026-11-23). 아니면 오래된 것부터.
     * 정렬·머리·줄 내용은 [Slot.show] 기준.
     * [within]은 경로 줄 기준(지금 보고 있는 기록).
     */
    @JvmName("linesFromSlots")
    fun lines(
        slots: List<Slot>,
        zone: ZoneId = ZoneId.systemDefault(),
        now: Long = System.currentTimeMillis(),
        newestFirst: Boolean = false,
        graph: ConnectionGraph? = null,
        within: GraphBlock? = null,
    ): List<Line> {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val out = ArrayList<Line>()
        var last: LocalDate? = null
        val ordered = if (newestFirst) slots.sortedByDescending { it.show.latest.createdAt } else slots.sortedBy { it.show.latest.createdAt }
        for (s in ordered) {
            val b = s.show.latest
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
            out += Item(
                s.show,
                "%02d:%02d".format(at.hour, at.minute),
                RecordSubtitle.clean(b.subtitle),
                PlanStatus.of(b, now),
                fields,
                links,
                underPath = graph?.let { underPath(it, within, b) },
                enter = s.show,
                until = b.endAt?.let { untilText(b.createdAt, it, zone) },
            )
        }
        return out
    }

    /** 하위 없이 묶음만 줄로(테스트·단순 목록). */
    fun lines(
        groups: List<RecordPath.Group>,
        zone: ZoneId = ZoneId.systemDefault(),
        now: Long = System.currentTimeMillis(),
        newestFirst: Boolean = false,
    ): List<Line> = lines(groups.map { Slot(it, it) }, zone, now, newestFirst)
}
