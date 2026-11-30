package com.arch.sns.core.domain.graph.stats

import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.graph.StatsPage
import com.arch.sns.core.domain.graph.StatsRange
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * 통계 화면(2026-11-14, 명세 "통계 화면: 에어테이블식 요약 줄"). 항목마다 요약 한 줄(항목 · 요약 방법 · 값),
 * 줄을 펼치면 그래프 하나, 묶으면 줄마다 묶음별 막대. 계산만 여기 두고 화면은 그리기만 한다.
 */

/** 요약 방법. [label]은 화면 글자. */
enum class Method(val label: String) {
    Sum("합계"), Average("평균"), Min("최소"), Max("최대"), Median("중앙값"),
    /** 쓰지 않음(2026-11-14 뺌, 궁금해하지 않을 것 같아서). 저장된 설정을 읽으려고 이름만 남긴다. 분포는 그래프 탭으로 본다. */
    Spread("가장 많은 구간"),
    Top("가장 많음"), Distinct("서로 다른 값"), Filled("채운 비율"), ListAverage("평균 개수"),
    CheckRate("체크 비율"), CheckCount("체크 수"),
    TotalDays("총 일수"), AverageDays("평균 일수"), FirstLast("처음~마지막"), AverageGap("평균 간격"),
    /** 목표 값 항목: 같은 단위의 더하는 값을 모두 더해 목표와 견준다. */
    GoalProgress("목표 대비"),
    TopRegion("가장 많은 지역"), Regions("다녀간 지역"),
}

/** 요약 값: 화면 글자, 막대·비교에 쓸 수, 값이 있던 기록 수. */
data class SummaryValue(val text: String, val number: Double, val count: Int)

/** 요약 줄 하나. [methods]는 ▾ 목록(첫 번째가 기본). */
data class SummaryRow(val field: StatField, val fieldKey: FieldKey, val guess: RoleGuess, val method: Method, val methods: List<Method>, val value: SummaryValue)

/** 묶는 기준. */
sealed interface GroupBy {
    val label: String
    object Title : GroupBy { override val label = "타이틀별" }
    object Keyword : GroupBy { override val label = "분류별" }
    object Region : GroupBy { override val label = "지역별" }
    /**
     * 하위 기록끼리 비교(2026-11-15, 예전 "상위 기록별"을 바꿈): 지금 보는 기록 바로 아래 기록 하나마다, 그 아래에 추가한 기록까지 한 묶음.
     * 예: 여름휴가 → 종로 2박(그 아래 숙박·식사 포함) · 부산 1박. 화면은 줄마다 막대 대신 비교 표([compare]).
     */
    object Children : GroupBy { override val label = "하위 기록끼리 비교" }
    data class Field(val field: StatField) : GroupBy { override val label get() = "${field.key}별" }
}

/** 묶음 하나의 막대. [thin]은 기록 2개 미만(흐리게). */
data class GroupBar(val name: String, val value: SummaryValue, val records: Int) {
    val thin: Boolean get() = records < 2
}

/** 자세히 줄(예전 이름 "더 알아보기"). */
data class ExtraRow(val name: String, val method: String, val value: String)

/** 펼친 그래프의 탭. */
enum class ChartTab(val label: String) {
    ByDate("날짜별"), Cumulative("쌓인 합계"), Compare("기간 비교"), Trend("값 변화"), Distribution("분포"),
    Share("비율"), ShareTrend("비율 변화"), CountStack("쌓인 횟수"), Days("일수"), SizeTrend("개수 변화"), GoalTrend("쓴 만큼"), Calendar("달력"),
}

/** 그래프에 그릴 값. */
sealed interface Chart {
    /** 세로 막대(날짜별, 분포, 일수). [texts]는 막대 위 글자. */
    data class Bars(val labels: List<String>, val values: List<Double>, val texts: List<String>) : Chart
    /** 꺾은선(선이 여럿이면 4색 + 회색). 빈 구간은 null. */
    data class Lines(val labels: List<String>, val names: List<String>, val values: List<List<Double?>>, val last: String, val goal: Double? = null, val goalText: String = "") : Chart
    /** 쌓인 막대(구간마다 값별). */
    data class Stack(val labels: List<String>, val names: List<String>, val bars: List<List<Int>>) : Chart
    /** 가로 막대(이름, 0~1, 오른쪽 글자). */
    data class Rows(val rows: List<Triple<String, Double, String>>) : Chart
    /** 달력: 달마다 칸, [marked]는 기간에 든 날(1부터). [firstDow]는 1일의 요일(월 0 ~ 일 6). */
    data class Calendar(val months: List<Month>) : Chart {
        data class Month(val label: String, val days: Int, val firstDow: Int, val marked: Set<Int>)
    }
    /** 기간 비교: 이전과 이번 합계 막대, 막대 안은 달마다 칸(이름, 값, 글자). [change]는 % 변화. */
    data class Compare(val prev: List<Triple<String, Double, String>>, val cur: List<Triple<String, Double, String>>, val prevText: String, val curText: String, val change: Int?) : Chart
}

object Summary {
    const val UNKNOWN = "모름"
    private val numeric = setOf("number", "percent", "score", "money")

    // ---------- 글자 ----------

    private fun trim1(d: Double): String {
        val r = (d * 10).roundToInt() / 10.0
        return if (r == Math.floor(r)) String.format(Locale.US, "%,d", r.toLong()) else String.format(Locale.US, "%,.1f", r)
    }

    /** 줄에 적는 짧은 수: `124만`, `1.2억`, `9,999`, `4.2`. */
    fun compact(d: Double): String {
        val a = abs(d)
        return when {
            a >= 100_000_000 -> trim1(d / 100_000_000) + "억"
            a >= 10_000 -> trim1(d / 10_000) + "만"
            else -> trim1(d)
        }
    }

    private fun moneyUnit(code: String) = GraphWire.moneyCodes.firstOrNull { it.first == code }?.second ?: code

    /** 항목 자료형에 맞춘 값 글자: 통화 `124만 원`, 점수 `4.2 / 5`, 백분율 `12.5%`. [plain]이면 점수 만점을 붙이지 않는다(합계). */
    fun format(d: Double, field: StatField, plain: Boolean = false): String = when (field.kind) {
        "money" -> "${compact(d)} ${moneyUnit(field.unit)}"
        "score" -> if (plain) compact(d) else "${trim1(d)} / ${field.unit}"
        "percent" -> "${trim1(d)}%"
        else -> compact(d)
    }

    private fun pct(d: Double) = "${d.roundToInt()}%"

    // ---------- 요약 ----------

    /** 이 항목에 쓸 수 있는 요약 방법(첫 번째가 기본). 비면 줄을 만들지 않는다. */
    fun methods(field: StatField, role: Role): List<Method> = when {
        role == Role.None -> emptyList()
        role == Role.Goal -> if (field.kind in numeric) listOf(Method.GoalProgress) else emptyList()
        field.kind in numeric ->
            if (role == Role.Sum) listOf(Method.Sum, Method.Average, Method.Min, Method.Max, Method.Median)
            else listOf(Method.Average, Method.Min, Method.Max, Method.Median, Method.Sum)
        field.kind == "check" -> listOf(Method.CheckRate, Method.CheckCount)
        field.kind == "items" || field.kind == "choices" -> listOf(Method.Top, Method.Distinct, Method.Filled, Method.ListAverage)
        field.kind == "choice" -> listOf(Method.Top, Method.Distinct, Method.Filled)
        field.kind == "text" -> listOf(Method.Top, Method.Distinct, Method.Filled)
        field.kind == "date" -> listOf(Method.TotalDays, Method.AverageDays, Method.FirstLast, Method.AverageGap)
        field.kind == "place" -> listOf(Method.TopRegion, Method.Regions)
        else -> emptyList()
    }

    private fun median(vs: List<Double>): Double {
        val s = vs.sorted()
        return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
    }

    private fun regionsOf(records: List<GraphBlock>, field: StatField): List<String> = records.mapNotNull { b ->
        val v = b.wire.firstOrNull { it["key"] == field.key && GraphWire.kindOf(it) == "place" }?.get("value") as? Map<*, *> ?: return@mapNotNull null
        val text = (v["area"] as? String)?.takeIf { it.isNotBlank() } ?: (v["address"] as? String)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        text.trim().split(Regex("\\s+")).firstOrNull()
    }

    /** 요약 값. 값이 하나도 없으면 null. */
    fun value(records: List<GraphBlock>, field: StatField, method: Method, zone: ZoneId = ZoneId.systemDefault()): SummaryValue? {
        when (method) {
            Method.Sum, Method.Average, Method.Min, Method.Max, Method.Median -> {
                val vs = records.mapNotNull { StatValues.number(it, field) }
                if (vs.isEmpty()) return null
                val d = when (method) {
                    Method.Sum -> vs.sum()
                    Method.Average -> vs.average()
                    Method.Min -> vs.min()
                    Method.Max -> vs.max()
                    else -> median(vs)
                }
                return SummaryValue(format(d, field, plain = method == Method.Sum), d, vs.size)
            }
            Method.Spread -> {
                val bins = bins(records.mapNotNull { StatValues.number(it, field) }, field)
                val top = bins.maxByOrNull { it.count }?.takeIf { it.count > 0 } ?: return null
                return SummaryValue("${top.label} ${pct(top.share)}", top.share, bins.sumOf { it.count })
            }
            Method.Top, Method.Distinct -> {
                val f = Series.relativeFrequency(records.mapNotNull { StatValues.values(it, field) })
                val top = f.rows.firstOrNull() ?: return null
                return if (method == Method.Top) SummaryValue("${top.value} ${pct(top.share)}", top.share, f.records)
                else SummaryValue("${f.rows.size}개", f.rows.size.toDouble(), f.records)
            }
            Method.Filled -> {
                if (records.isEmpty()) return null
                val n = records.count { StatValues.values(it, field) != null }
                if (n == 0) return null
                val share = n * 100.0 / records.size
                return SummaryValue(pct(share), share, n)
            }
            Method.ListAverage -> {
                val s = Series.listSizes(records.map { it.title to StatValues.list(it, field) }) ?: return null
                return SummaryValue("${trim1(s.average)}개", s.average, s.sizes.size)
            }
            Method.CheckRate, Method.CheckCount -> {
                val vs = records.mapNotNull { StatValues.values(it, field)?.firstOrNull() }
                if (vs.isEmpty()) return null
                val yes = vs.count { it == "네" }
                val share = yes * 100.0 / vs.size
                return if (method == Method.CheckRate) SummaryValue(pct(share), share, vs.size) else SummaryValue("${yes}개", yes.toDouble(), vs.size)
            }
            Method.TotalDays, Method.AverageDays -> {
                val ds = records.mapNotNull { b -> StatValues.period(b, field)?.let { Series.periodDays(it, zone) }?.days }
                if (ds.isEmpty()) return null
                return if (method == Method.TotalDays) SummaryValue("${ds.sum()}일", ds.sum().toDouble(), ds.size)
                else SummaryValue("${trim1(ds.average())}일", ds.average(), ds.size)
            }
            Method.FirstLast, Method.AverageGap -> {
                val ps = records.mapNotNull { b -> StatValues.period(b, field)?.let { Series.periodDays(it, zone) } }.sortedBy { it.start }
                if (ps.isEmpty()) return null
                if (method == Method.AverageGap) {
                    if (ps.size < 2) return null
                    val gap = (ps.last().start - ps.first().start) / 86_400_000.0 / (ps.size - 1)
                    return SummaryValue("${trim1(gap)}일", gap, ps.size)
                }
                val a = java.time.Instant.ofEpochMilli(ps.first().start).atZone(zone).toLocalDate()
                val b = java.time.Instant.ofEpochMilli(ps.maxOf { it.end }).atZone(zone).toLocalDate()
                fun d(x: java.time.LocalDate, year: Boolean) = (if (year) "${x.year % 100}." else "") + "${x.monthValue}.${x.dayOfMonth}"
                val year = a.year != b.year
                return SummaryValue("${d(a, year)} ~ ${d(b, year)}", (java.time.temporal.ChronoUnit.DAYS.between(a, b) + 1).toDouble(), ps.size)
            }
            Method.GoalProgress -> return null // 다른 항목이 필요해 [goal]로 따로 계산한다
            Method.TopRegion, Method.Regions -> {
                val cities = regionsOf(records, field)
                if (cities.isEmpty()) return null
                val counts = cities.groupingBy { it }.eachCount().entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                val share = counts.first().value * 100.0 / cities.size
                return if (method == Method.TopRegion) SummaryValue("${counts.first().key} ${pct(share)}", share, cities.size)
                else SummaryValue("${counts.size}곳", counts.size.toDouble(), cities.size)
            }
        }
    }

    /**
     * 목표 대비: 가장 최근에 적은 목표 값과, 같은 자료형·단위의 더하는 값 항목들([sums])을 모두 더한 값.
     * `73% · 남은 27만 원`, 넘으면 `112% · 넘은 12만 원`. 목표가 0 이하거나 더할 항목이 없으면 null.
     */
    fun goal(records: List<GraphBlock>, field: StatField, sums: List<StatField>): SummaryValue? {
        val target = records.sortedBy { it.createdAt }.mapNotNull { StatValues.number(it, field) }.lastOrNull()?.takeIf { it > 0 } ?: return null
        val same = sums.filter { it.kind == field.kind && it.unit == field.unit }
        if (same.isEmpty()) return null
        val spent = records.sumOf { b -> same.sumOf { StatValues.number(b, it) ?: 0.0 } }
        val share = spent / target * 100
        val rest = target - spent
        val tail = if (rest >= 0) "남은 ${format(rest, field, plain = true)}" else "넘은 ${format(-rest, field, plain = true)}"
        return SummaryValue("${pct(share)} · $tail", share, records.count { b -> same.any { StatValues.number(b, it) != null } })
    }

    /**
     * 요약 줄들(양식 순서). 값이 없는 항목·통계 안 하는 항목은 뺀다. [roles]는 사용자가 고친 역할, [picked]는 고른 요약 방법.
     * 글자 항목인데 값이 모두 달라 "가장 많음"이 뜻 없으면(3개 이상) 기본을 채운 비율로.
     */
    fun rows(records: List<GraphBlock>, roles: Map<FieldKey, Role> = emptyMap(), picked: Map<FieldKey, Method> = emptyMap(), zone: ZoneId = ZoneId.systemDefault()): List<SummaryRow> {
        val keywordOf = HashMap<StatField, String>()
        for (b in records) for (f in StatValues.fields(listOf(b))) keywordOf.putIfAbsent(f, b.keyword)
        val fields = StatValues.fields(records)
        fun keyOf(f: StatField) = FieldKey(keywordOf[f].orEmpty(), f.key, f.unit)
        val sums = fields.filter { it.kind in numeric && RoleRules.infer(keyOf(it), it.kind, roles).role == Role.Sum }
        return fields.mapNotNull { field ->
            val key = keyOf(field)
            val guess = RoleRules.infer(key, field.kind, roles)
            val ms = methods(field, guess.role)
            if (ms.isEmpty()) return@mapNotNull null
            var method = picked[key]?.takeIf { it in ms } ?: ms.first()
            if (key !in picked && field.kind == "text") {
                val f = Series.relativeFrequency(records.mapNotNull { StatValues.values(it, field) })
                if (f.records >= 3 && f.rows.firstOrNull()?.count == 1) method = Method.Filled
            }
            val v = (if (method == Method.GoalProgress) goal(records, field, sums) else value(records, field, method, zone)) ?: return@mapNotNull null
            SummaryRow(field, key, guess, method, ms, v)
        }
    }

    /** 숨긴 것 하나: 칩 글자와 무엇을 되돌리나. */
    sealed interface Hidden {
        val label: String
        /** "통계에서 빼기"로 뺀 항목. */
        data class Field(val key: FieldKey) : Hidden { override val label get() = key.key }
        /** 이름으로 목표(예산)로 봤는데 숨긴 것: 다시 목표로. */
        data class Goal(val key: FieldKey) : Hidden { override val label get() = "${key.key} 목표" }
        /** 숨긴 자세히 줄. */
        data class Extra(val name: String) : Hidden { override val label get() = name }
    }

    /** 숨긴 것들(요약 줄 아래 "숨긴 것" 칩으로 되돌린다). [extras]는 지금 계산된 자세히 줄. */
    fun hidden(records: List<GraphBlock>, prefs: StatsPrefs, extras: List<ExtraRow>): List<Hidden> {
        val out = LinkedHashSet<Hidden>()
        for (b in records) for (f in StatValues.fields(listOf(b))) {
            val key = FieldKey(b.keyword, f.key, f.unit)
            val role = prefs.roles[key] ?: continue
            if (role == Role.None) out += Hidden.Field(key)
            else if (role != Role.Goal && RoleRules.infer(key, f.kind).role == Role.Goal) out += Hidden.Goal(key)
        }
        extras.filter { it.name in prefs.hidden }.forEach { out += Hidden.Extra(it.name) }
        return out.toList()
    }

    /** 사용자가 "통계 안 함"으로 뺀 항목(다시 넣을 수 있게 화면 아래에 보인다). */
    fun excluded(records: List<GraphBlock>, roles: Map<FieldKey, Role>): List<FieldKey> {
        if (roles.none { it.value == Role.None }) return emptyList()
        val out = LinkedHashSet<FieldKey>()
        for (b in records) for (f in StatValues.fields(listOf(b))) {
            val key = FieldKey(b.keyword, f.key, f.unit)
            if (roles[key] == Role.None) out += key
        }
        return out.toList()
    }

    // ---------- 묶기 ----------

    /** 묶을 수 있는 기준: 타이틀·분류(둘 이상일 때), 지역(있을 때), 세는 값 항목(값이 둘 이상이고 모두 다르지는 않을 때). */
    fun groupOptions(records: List<GraphBlock>, rows: List<SummaryRow>, branchOf: ((GraphBlock) -> GraphBlock?)? = null): List<GroupBy> = buildList {
        // 하위 기록끼리: 기록이 2개 이상인 하위 기록이 둘 이상일 때만(하위 기록 범위에서 [branchOf]를 넘길 때).
        if (branchOf != null && records.mapNotNull { branchOf(it)?.id }.groupingBy { it }.eachCount().count { it.value >= 2 } >= 2) add(GroupBy.Children)
        if (records.map { ConnectionGraph.normalize(it.title) }.toSet().size > 1) add(GroupBy.Title)
        if (records.map { it.keyword }.toSet().size > 1) add(GroupBy.Keyword)
        if (records.any { StatsPage.regionOf(it) != null }) add(GroupBy.Region)
        for (r in rows) {
            if (r.field.kind !in setOf("text", "items", "check", "choice", "choices")) continue
            val f = Series.relativeFrequency(records.mapNotNull { StatValues.values(it, r.field) })
            if (f.rows.size >= 2 && f.rows.first().count >= 2) add(GroupBy.Field(r.field))
        }
    }

    /** 나눠 볼 때 보일 줄: 나눈 기준 자신은 뺀다(동행별이면 동행 줄, 지역별이면 장소 줄. "동행별 동행"은 뜻이 없다). */
    fun visible(rows: List<SummaryRow>, by: GroupBy?): List<SummaryRow> = when (by) {
        is GroupBy.Field -> rows.filter { it.field != by.field }
        GroupBy.Region -> rows.filter { it.field.kind != "place" }
        else -> rows
    }

    /** 묶음들(기록 많은 순, 같으면 이름순, 모름은 맨 아래). 리스트 항목으로 묶으면 한 기록이 여러 묶음에 든다. */
    fun groups(records: List<GraphBlock>, by: GroupBy, branchOf: (GraphBlock) -> GraphBlock? = { null }): List<Pair<String, List<GraphBlock>>> {
        val map = LinkedHashMap<String, MutableList<GraphBlock>>()
        val titles = HashMap<String, String>()
        for (b in records) {
            val names: List<String> = when (by) {
                GroupBy.Title -> listOf(ConnectionGraph.normalize(b.title).also { titles[it] = b.title })
                GroupBy.Keyword -> listOf(b.keyword)
                GroupBy.Region -> listOf(StatsPage.regionOf(b)?.city ?: UNKNOWN)
                GroupBy.Children -> listOf(branchOf(b)?.let { br -> "\u0000${br.id}".also { titles[it] = br.title } } ?: UNKNOWN)
                is GroupBy.Field -> StatValues.values(b, by.field)?.distinct() ?: listOf(UNKNOWN)
            }
            for (n in names) map.getOrPut(n) { mutableListOf() } += b
        }
        return map.entries.map { (titles[it.key] ?: it.key) to it.value.toList() }
            .sortedWith(compareBy<Pair<String, List<GraphBlock>>> { it.first == UNKNOWN }.thenByDescending { it.second.size }.thenBy { it.first })
    }

    /** 요약 줄 아래 묶음별 막대(값 큰 순, 모름은 맨 아래, [limit]개까지). 값이 없는 묶음은 뺀다. */
    fun groupBars(groups: List<Pair<String, List<GraphBlock>>>, field: StatField, method: Method, limit: Int = 6, zone: ZoneId = ZoneId.systemDefault()): List<GroupBar> =
        groups.mapNotNull { (name, list) -> value(list, field, method, zone)?.let { GroupBar(name, it, list.size) } }
            .sortedWith(compareBy<GroupBar> { it.name == UNKNOWN }.thenByDescending { it.value.number }.thenBy { it.name })
            .take(limit)

    /** 하위 기록끼리 비교 표: 열은 하위 기록(기록 많은 순 [max]개), 줄은 숫자 항목(그 줄의 요약 방법으로). */
    data class CompareTable(val names: List<String>, val counts: List<Int>, val rows: List<Pair<SummaryRow, List<SummaryValue?>>>) {
        /** 줄마다 가장 큰 값의 열(진하게). 값이 하나뿐이거나 모두 같으면 null. */
        fun best(row: Int): Int? {
            val ns = rows[row].second.map { it?.number }
            val mx = ns.filterNotNull().maxOrNull() ?: return null
            return if (ns.count { it == mx } == 1 && ns.count { it != null } > 1) ns.indexOf(mx) else null
        }
    }

    fun compare(groups: List<Pair<String, List<GraphBlock>>>, rows: List<SummaryRow>, max: Int = 3, zone: ZoneId = ZoneId.systemDefault()): CompareTable? {
        val gs = groups.filter { it.first != UNKNOWN && it.second.size >= 2 }.sortedByDescending { it.second.size }.take(max)
        if (gs.size < 2) return null
        val numRows = rows.filter { it.field.kind in numeric && it.method != Method.GoalProgress }
            .map { r -> r to gs.map { (_, list) -> value(list, r.field, r.method, zone) } }
            .filter { (_, vs) -> vs.any { it != null } }
        return CompareTable(gs.map { it.first }, gs.map { it.second.size }, numRows)
    }

    // ---------- 바뀐 점 ----------

    /** 이전 기간과 달라진 것 두 줄까지(크게 달라진 순). 수는 10% 이상, 가장 많은 값의 비율은 15%p 이상(양쪽 기록 5개 이상)일 때만. */
    fun changes(rows: List<SummaryRow>, records: List<GraphBlock>, prev: List<GraphBlock>, periodLabel: String, zone: ZoneId = ZoneId.systemDefault()): List<String> {
        if (prev.isEmpty()) return emptyList()
        val out = mutableListOf<Pair<Double, String>>()
        for (r in rows) {
            if (r.guess.role == Role.Divisor) continue // 박·인원이 달라진 것은 소식이 아니다
            when (r.method) {
                Method.Sum, Method.Average -> {
                    val p = value(prev, r.field, r.method, zone)?.number ?: continue
                    if (p <= 0.0) continue
                    val d = (r.value.number - p) / p * 100
                    if (abs(d) < 10) continue
                    val name = if (r.method == Method.Average) "${r.field.key} 평균" else r.field.key
                    out += abs(d) to "이전 ${periodLabel}보다 $name ${if (d > 0) "+" else "−"}${abs(d).roundToInt()}%"
                }
                Method.Top -> {
                    val cur = Series.relativeFrequency(records.mapNotNull { StatValues.values(it, r.field) })
                    val old = Series.relativeFrequency(prev.mapNotNull { StatValues.values(it, r.field) })
                    if (cur.records < Series.MIN_PERCENT_RECORDS || old.records < Series.MIN_PERCENT_RECORDS) continue
                    val top = cur.rows.firstOrNull() ?: continue
                    val before = old.rows.firstOrNull { it.value == top.value }?.share ?: 0.0
                    val d = top.share - before
                    if (abs(d) < 15) continue
                    out += abs(d) to "요즘 ${r.field.key} ${top.value} 비율이 ${if (d > 0) "늘었어요" else "줄었어요"} (${pct(before)} → ${pct(top.share)})"
                }
                else -> Unit
            }
        }
        return out.sortedByDescending { it.first }.take(2).map { it.second }
    }

    // ---------- 자세히 ----------

    private fun divisorName(key: String): String {
        val unit = Regex("""\((.*?)\)""").findAll(key).lastOrNull()?.groupValues?.get(1)?.trim()
        val k = key.replace(" ", "")
        return when {
            !unit.isNullOrEmpty() -> unit
            k.contains("인원") || k == "명" || k == "사람" -> "인"
            else -> k
        }
    }

    /**
     * 계산으로 생기는 줄: 더하는 값 ÷ 나누는 값(`1박 숙박비`, 기간 항목이 있으면 박 수로도), 여러 번 기록한 타이틀(`다시 간 곳`).
     * 같은 기록에 두 값이 함께 있는 것만 나눈다.
     */
    fun extras(records: List<GraphBlock>, rows: List<SummaryRow>, zone: ZoneId = ZoneId.systemDefault()): List<ExtraRow> = buildList {
        val sums = rows.filter { it.guess.role == Role.Sum && it.field.kind in numeric }
        val divisors = rows.filter { it.guess.role == Role.Divisor && it.field.kind in numeric }
        val periods = rows.filter { it.field.kind == "date" }
        for (s in sums) {
            for (d in divisors) {
                val both = records.mapNotNull { b -> StatValues.number(b, s.field)?.let { a -> StatValues.number(b, d.field)?.takeIf { it > 0 }?.let { a to it } } }
                if (both.isEmpty()) continue
                add(ExtraRow("1${divisorName(d.field.key)} ${s.field.key}", "평균", format(both.sumOf { it.first } / both.sumOf { it.second }, s.field, plain = true)))
            }
            if (divisors.none { divisorName(it.field.key) == "박" }) for (p in periods) {
                val both = records.mapNotNull { b ->
                    val nights = StatValues.period(b, p.field)?.let { Series.periodDays(it, zone) }?.nights?.takeIf { it > 0 } ?: return@mapNotNull null
                    StatValues.number(b, s.field)?.let { it to nights }
                }
                if (both.isEmpty()) continue
                add(ExtraRow("1박 ${s.field.key}", "평균", format(both.sumOf { it.first } / both.sumOf { it.second }, s.field, plain = true)))
            }
        }
        val again = StatsPage.titleRanking(records).filter { it.count >= 2 }
        if (again.isNotEmpty() && again.size < records.size) {
            val place = records.any { StatsPage.regionOf(it) != null }
            add(ExtraRow(if (place) "다시 간 곳" else "다시 기록한 것", "${again.size}${if (place) "곳" else "개"}", "${again.first().title} ${again.first().count}번"))
        }
    }

    // ---------- 그래프 ----------

    /** 요약 방법에 맞는 그래프 탭(첫 번째가 기본, 3개까지). [hasPrev]는 이전 기간과 비교할 수 있나. */
    fun tabs(field: StatField, method: Method, hasPrev: Boolean): List<ChartTab> = when (method) {
        Method.Sum -> listOfNotNull(ChartTab.ByDate, ChartTab.Cumulative, ChartTab.Compare.takeIf { hasPrev })
        Method.Average, Method.Min, Method.Max, Method.Median -> listOf(ChartTab.Trend, ChartTab.Distribution)
        Method.Spread -> listOf(ChartTab.Distribution, ChartTab.Trend)
        Method.Top, Method.Distinct, Method.Filled -> listOf(ChartTab.Share, ChartTab.ShareTrend, ChartTab.CountStack)
        Method.ListAverage -> listOf(ChartTab.SizeTrend, ChartTab.Share)
        Method.CheckRate, Method.CheckCount -> listOf(ChartTab.ShareTrend)
        Method.TotalDays, Method.AverageDays, Method.FirstLast, Method.AverageGap -> listOf(ChartTab.Calendar, ChartTab.Days)
        Method.GoalProgress -> listOf(ChartTab.GoalTrend)
        Method.TopRegion, Method.Regions -> listOf(ChartTab.Share)
    }

    /**
     * 분포 칸: 점수는 만점에 맞춘 칸([Series.distribution]), 그 밖의 숫자는 최소~최대를 5칸으로(값이 모두 같으면 한 칸).
     */
    fun bins(values: List<Double>, field: StatField): List<DistBin> {
        if (values.isEmpty()) return emptyList()
        if (field.kind == "score") return Series.distribution(values, field.unit.toIntOrNull() ?: 5)
        val lo = values.min(); val hi = values.max()
        fun label(a: Double, b: Double) = if (field.kind == "money") "${compact(a)}~${compact(b)}" else "${trim1(a)}~${trim1(b)}"
        if (hi <= lo) return listOf(DistBin(format(lo, field, plain = true), lo, hi, values.size, 100.0))
        val n = 5
        val step = (hi - lo) / n
        val counts = IntArray(n)
        for (v in values) counts[((v - lo) / step).toInt().coerceIn(0, n - 1)]++
        return (0 until n).map { k ->
            val a = lo + step * k; val b = if (k == n - 1) hi else lo + step * (k + 1)
            DistBin(label(a, b), a, b, counts[k], counts[k] * 100.0 / values.size)
        }
    }

    private fun sums(records: List<GraphBlock>, field: StatField, buckets: List<Bucket>): List<Double> {
        val out = DoubleArray(buckets.size)
        for (b in records) {
            val v = StatValues.number(b, field) ?: continue
            val i = Buckets.indexOf(buckets, b.createdAt)
            if (i >= 0) out[i] += v
        }
        return out.toList()
    }

    private fun averages(records: List<GraphBlock>, buckets: List<Bucket>, of: (GraphBlock) -> Double?): List<Double?> {
        val sum = DoubleArray(buckets.size)
        val n = IntArray(buckets.size)
        for (b in records) {
            val v = of(b) ?: continue
            val i = Buckets.indexOf(buckets, b.createdAt)
            if (i >= 0) { sum[i] += v; n[i]++ }
        }
        return buckets.indices.map { if (n[it] == 0) null else sum[it] / n[it] }
    }

    private fun cells(records: List<GraphBlock>, field: StatField, r: StatsRange, zone: ZoneId): List<Triple<String, Double, String>> {
        val unit = if (r.days <= 31) BucketUnit.Week else BucketUnit.Month
        val buckets = Buckets.build(r.from, r.to, unit, zone)
        return sums(records, field, buckets).mapIndexed { i, v -> Triple(buckets[i].label, v, format(v, field, plain = true)) }
    }

    /** 탭 하나의 그래프 값. 그릴 것이 없으면 null. */
    /** 목표와 견줄 더하는 값 항목들(같은 자료형·단위). 화면이 [chart]의 [sums]로 넘긴다. */
    fun sumFields(rows: List<SummaryRow>): List<StatField> = rows.filter { it.guess.role == Role.Sum && it.field.kind in numeric }.map { it.field }

    /**
     * 탭 하나의 그래프 값. 그릴 것이 없으면 null. [sums]는 목표 그래프(쓴 만큼)에서 더할 항목(목표와 같은 자료형·단위만 쓴다).
     */
    fun chart(tab: ChartTab, records: List<GraphBlock>, prev: List<GraphBlock>, field: StatField, range: StatsRange, zone: ZoneId = ZoneId.systemDefault(), sums: List<StatField> = emptyList()): Chart? {
        val buckets = Buckets.build(range.from, range.to, zone = zone)
        val labels = buckets.map { it.label }
        val points = records.mapNotNull { b -> StatValues.values(b, field)?.let { b.createdAt to it } }
        return when (tab) {
            ChartTab.ByDate -> sums(records, field, buckets).let { vs -> Chart.Bars(labels, vs, vs.map { if (it == 0.0) "0" else compact(it) }) }
            ChartTab.GoalTrend -> {
                // 쓴 만큼: 같은 단위 더하는 값의 쌓인 합계 선 + 목표 가로 점선(2026-11-14).
                val target = records.sortedBy { it.createdAt }.mapNotNull { StatValues.number(it, field) }.lastOrNull()?.takeIf { it > 0 } ?: return null
                val same = sums.filter { it.kind == field.kind && it.unit == field.unit }
                if (same.isEmpty()) return null
                val per = DoubleArray(buckets.size)
                for (f in same) sums(records, f, buckets).forEachIndexed { i, v -> per[i] += v }
                val vs = Series.cumulative(per.toList())
                Chart.Lines(labels, listOf(field.key), listOf(vs), format(vs.lastOrNull() ?: 0.0, field, plain = true), target, "${field.key} ${format(target, field, plain = true)}")
            }
            ChartTab.Cumulative -> Series.cumulative(sums(records, field, buckets)).let { vs -> Chart.Lines(labels, listOf(field.key), listOf(vs), format(vs.lastOrNull() ?: 0.0, field, plain = true)) }
            ChartTab.Compare -> {
                val before = StatsPage.previous(range)
                val p = cells(prev, field, before, zone)
                val c = cells(records, field, range, zone)
                val ps = p.sumOf { it.second }
                val cs = c.sumOf { it.second }
                Chart.Compare(p, c, format(ps, field, plain = true), format(cs, field, plain = true), if (ps > 0) ((cs - ps) / ps * 100).roundToInt() else null)
            }
            ChartTab.Trend -> {
                val vs = averages(records, buckets) { StatValues.number(it, field) }
                if (vs.all { it == null }) null else Chart.Lines(labels, listOf(field.key), listOf(vs), vs.lastOrNull { it != null }?.let { format(it, field) }.orEmpty())
            }
            ChartTab.Distribution -> {
                val bins = bins(records.mapNotNull { StatValues.number(it, field) }, field)
                if (bins.isEmpty()) null else Chart.Bars(bins.map { it.label }, bins.map { it.count.toDouble() }, bins.map { "${it.count}" })
            }
            ChartTab.Calendar -> {
                // 기간 항목이 걸친 날을 달력에(고른 기간 안, 최근 3달까지).
                val days = HashSet<java.time.LocalDate>()
                for (b in records) {
                    val p = StatValues.period(b, field)?.let { Series.periodDays(it, zone) } ?: continue
                    var d = java.time.Instant.ofEpochMilli(p.start).atZone(zone).toLocalDate()
                    repeat(p.days.coerceAtMost(366)) { days += d; d = d.plusDays(1) }
                }
                if (days.isEmpty()) return null
                val months = days.map { java.time.YearMonth.from(it) }.toSortedSet().toList().takeLast(3)
                Chart.Calendar(months.map { ym ->
                    Chart.Calendar.Month(
                        if (months.first().year != months.last().year || ym.year != java.time.LocalDate.now(zone).year) "${ym.year}년 ${ym.monthValue}월" else "${ym.monthValue}월",
                        ym.lengthOfMonth(), ym.atDay(1).dayOfWeek.value - 1,
                        days.filter { java.time.YearMonth.from(it) == ym }.map { it.dayOfMonth }.toSet(),
                    )
                })
            }
            ChartTab.Share -> {
                if (field.kind == "place") {
                    val cities = regionsOf(records, field)
                    if (cities.isEmpty()) return null
                    Chart.Rows(cities.groupingBy { it }.eachCount().entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).take(6)
                        .map { Triple(it.key, it.value.toDouble() / cities.size, "${pct(it.value * 100.0 / cities.size)} · ${it.value}번") })
                } else {
                    val f = Series.relativeFrequency(points.map { it.second })
                    if (f.rows.isEmpty()) null else Chart.Rows(f.rows.take(6).map { Triple(it.value, it.share / 100, "${pct(it.share)} · ${it.count}번") })
                }
            }
            ChartTab.ShareTrend -> {
                if (points.isEmpty()) return null
                val l = Series.frequencyLines(points, buckets)
                if (field.kind == "check") {
                    val i = l.names.indexOf("네")
                    val vs = if (i >= 0) l.values[i] else buckets.indices.map { k -> if (l.values.firstOrNull()?.get(k) == null) null else 0.0 }
                    Chart.Lines(labels, listOf("네"), listOf(vs), vs.lastOrNull { it != null }?.let { pct(it) }.orEmpty())
                } else Chart.Lines(labels, l.names, l.values, "")
            }
            ChartTab.CountStack -> if (points.isEmpty()) null else Series.frequencyBars(points, buckets, cumulative = true).let { Chart.Stack(labels, it.names, it.bars) }
            ChartTab.Days -> {
                val ds = records.mapNotNull { b -> StatValues.period(b, field)?.let { Series.periodDays(it, zone) }?.let { b.title to it.days } }.takeLast(12)
                if (ds.isEmpty()) null else Chart.Bars(ds.map { it.first }, ds.map { it.second.toDouble() }, ds.map { "${it.second}일" })
            }
            ChartTab.SizeTrend -> {
                val vs = averages(records, buckets) { b -> StatValues.list(b, field)?.count { it.isNotBlank() }?.takeIf { it > 0 }?.toDouble() }
                if (vs.all { it == null }) null else Chart.Lines(labels, listOf(field.key), listOf(vs), vs.lastOrNull { it != null }?.let { "${trim1(it)}개" }.orEmpty())
            }
        }
    }
}
