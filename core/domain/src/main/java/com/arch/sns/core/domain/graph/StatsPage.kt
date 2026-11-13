package com.arch.sns.core.domain.graph

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/*
 * 통계 페이지(2026-11-11). 기록 하나에서 세 가지 범위로 통계를 낸다. 저장하지 않고 그릴 때 계산한다.
 * - 같은 기록: 같은 종류·타이틀 기록들([RecordStats]).
 * - 타이틀 비교: 같은 종류의 모든 기록을 타이틀별로(많이 기록한 순위, 숫자 항목의 타이틀별 평균·범위).
 * - 하위 기록: 이 기록 아래(손자까지)의 기록들. 통화 항목을 모두 더해 쓴 돈, 종류별, 날짜별, 장소별.
 * 기간(1개월·3개월·6개월·1년·전체·직접)을 고르면 그 기간의 기록만 센다. 이전 같은 길이 기간과 비교한다.
 */

enum class StatsScope { Same, Kind, Children }

enum class StatsPeriod(val label: String, val days: Int) {
    M1("1개월", 30), M3("3개월", 91), M6("6개월", 182), Y1("1년", 365), All("전체", 0), Custom("직접", 0),
}

/** 기간(양 끝 포함, 밀리초). */
data class StatsRange(val from: Long, val to: Long) {
    operator fun contains(t: Long): Boolean = t in from..to
    val days: Int get() = (((to - from) / StatsPage.DAY) + 1).toInt().coerceAtLeast(1)
}

/** 통화 금액(코드별). [unit]은 보일 단위(원, 엔…). */
data class Money(val code: String, val unit: String, val amount: Double)

object StatsPage {
    const val DAY = 86_400_000L

    // ---------- 범위 ----------

    /** 이 기록에서 볼 수 있는 범위(같은 기록 → 타이틀 비교 → 하위 기록 순). */
    fun scopes(graph: ConnectionGraph, block: GraphBlock): List<StatsScope> = buildList {
        if (graph.sameRecords(block).isNotEmpty()) add(StatsScope.Same)
        val titles = graph.blocks.filter { it.keyword == block.keyword }.map { ConnectionGraph.normalize(it.title) }.toSet()
        if (titles.size > 1) add(StatsScope.Kind)
        if (descendants(graph, block).isNotEmpty()) add(StatsScope.Children)
    }

    /** 아래의 모든 기록(손자까지, 순환이 있어도 멈춘다). */
    fun descendants(graph: ConnectionGraph, block: GraphBlock): List<GraphBlock> {
        val out = mutableListOf<GraphBlock>()
        val seen = hashSetOf(block.id)
        val stack = ArrayDeque(graph.children[block.id].orEmpty())
        while (stack.isNotEmpty()) {
            val c = stack.removeLast()
            if (!seen.add(c.id)) continue
            out += c
            stack.addAll(graph.children[c.id].orEmpty())
        }
        return out
    }

    /** 범위의 기록들(오래된 것부터). */
    fun records(graph: ConnectionGraph, block: GraphBlock, scope: StatsScope): List<GraphBlock> = when (scope) {
        StatsScope.Same -> graph.sameRecords(block).ifEmpty { listOf(block) }
        StatsScope.Kind -> graph.blocks.filter { it.keyword == block.keyword }
        StatsScope.Children -> descendants(graph, block)
    }.sortedWith(compareBy<GraphBlock> { it.createdAt }.thenBy { it.id })

    // ---------- 기간 ----------

    private fun day(t: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
    private fun start(d: LocalDate, zone: ZoneId): Long = d.atStartOfDay(zone).toInstant().toEpochMilli()
    private fun end(d: LocalDate, zone: ZoneId): Long = start(d.plusDays(1), zone) - 1

    /**
     * 고른 기간. 전체는 첫 기록 날부터 마지막 기록 날까지, 1개월 등은 오늘까지 거꾸로 N일, 직접은 [custom](없으면 전체).
     * [records]가 비면 오늘 하루.
     */
    fun range(records: List<GraphBlock>, period: StatsPeriod, now: Long, custom: StatsRange? = null, zone: ZoneId = ZoneId.systemDefault()): StatsRange {
        val today = day(now, zone)
        val all = if (records.isEmpty()) StatsRange(start(today, zone), end(today, zone))
        else StatsRange(start(day(records.minOf { it.createdAt }, zone), zone), end(day(records.maxOf { it.createdAt }, zone), zone))
        return when (period) {
            StatsPeriod.All -> all
            StatsPeriod.Custom -> custom?.let { StatsRange(start(day(it.from, zone), zone), end(day(it.to, zone), zone)) }?.takeIf { it.from <= it.to } ?: all
            else -> StatsRange(start(today.minusDays(period.days - 1L), zone), end(today, zone))
        }
    }

    /** 바로 앞의 같은 길이 기간(비교용). */
    fun previous(r: StatsRange): StatsRange = StatsRange(r.from - (r.to - r.from + 1), r.from - 1)

    fun inRange(records: List<GraphBlock>, r: StatsRange): List<GraphBlock> = records.filter { it.createdAt in r }

    // ---------- 값 읽기 ----------

    private fun unitOf(code: String) = GraphWire.moneyCodes.firstOrNull { it.first == code }?.second ?: code

    /** 이 기록의 통화 항목들(항목 이름 상관없이). */
    fun money(block: GraphBlock): List<Money> = block.wire.mapNotNull { f ->
        if (GraphWire.kindOf(f) != "money") return@mapNotNull null
        val v = (f["value"] as? Number)?.toDouble() ?: return@mapNotNull null
        val code = GraphWire.moneyCode(f)
        Money(code, unitOf(code), v)
    }

    /** 키 이름이 [key]인 숫자 값(숫자·백분율·점수·통화). */
    fun numberOf(block: GraphBlock, key: String): Double? =
        block.wire.firstOrNull { (it["key"] as? String)?.trim() == key && GraphWire.kindOf(it) in NUMERIC }?.let { (it["value"] as? Number)?.toDouble() }

    /** 키 이름이 [key]인 리스트·텍스트 값들(쉼표로 나눔). */
    fun wordsOf(block: GraphBlock, key: String): List<String> {
        val v = block.wire.firstOrNull { (it["key"] as? String)?.trim() == key }?.get("value") ?: return emptyList()
        if (v is Boolean) return listOf(GraphWire.checkText(v))
        val raw = if (v is List<*>) v.map { it?.toString().orEmpty() } else v.toString().split(',')
        return raw.map { it.trim() }.filter { it.isNotEmpty() }
    }

    /** 장소 이름: "이름" 항목, 없으면 장소 칸의 이름. */
    fun placeName(block: GraphBlock): String? {
        block.wire.firstOrNull { (it["key"] as? String)?.trim() == "이름" }?.get("value")?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        return block.wire.firstOrNull { GraphWire.kindOf(it) == "place" }?.let { ((it["value"] as? Map<*, *>)?.get("name") as? String)?.trim() }?.takeIf { it.isNotEmpty() }
    }

    private val NUMERIC = setOf("number", "percent", "score", "money")

    // ---------- 지역(2026-11-11) ----------

    /** 기록의 지역: 시·도와 구·군. */
    data class Region(val city: String, val district: String?)

    data class RegionCount(val name: String, val count: Int)

    /**
     * 지역은 장소 칸(키 "장소" 먼저)의 area(카카오 `시 구 동`), 없으면 그 주소, 없으면 "주소" 항목 글자에서 앞 두 낱말.
     * 확인 안 된 장소(이름만)는 지역이 없다.
     */
    fun regionOf(block: GraphBlock): Region? {
        val places = block.wire.filter { GraphWire.kindOf(it) == "place" }
        val place = (places.firstOrNull { (it["key"] as? String)?.trim() == "장소" } ?: places.firstOrNull())?.get("value") as? Map<*, *>
        val text = (place?.get("area") as? String)?.takeIf { it.isNotBlank() }
            ?: (place?.get("address") as? String)?.takeIf { it.isNotBlank() }
            ?: block.wire.firstOrNull { (it["key"] as? String)?.trim() == "주소" }?.get("value")?.toString()?.takeIf { it.isNotBlank() }
            ?: return null
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val city = words.firstOrNull() ?: return null
        return Region(city, words.getOrNull(1))
    }

    /** 시·도별 기록 수(많은 순, 같으면 이름순). */
    fun cities(records: List<GraphBlock>): List<RegionCount> =
        records.mapNotNull { regionOf(it)?.city }.groupingBy { it }.eachCount().map { RegionCount(it.key, it.value) }
            .sortedWith(compareByDescending<RegionCount> { it.count }.thenBy { it.name })

    /** 한 시·도 안의 구·군별 기록 수. */
    fun districts(records: List<GraphBlock>, city: String): List<RegionCount> =
        records.mapNotNull { regionOf(it)?.takeIf { r -> r.city == city }?.district }.groupingBy { it }.eachCount().map { RegionCount(it.key, it.value) }
            .sortedWith(compareByDescending<RegionCount> { it.count }.thenBy { it.name })

    /** 지역으로 거르기. [city]가 null이면 그대로. */
    fun inRegion(records: List<GraphBlock>, city: String?, district: String? = null): List<GraphBlock> =
        if (city == null) records else records.filter { b -> regionOf(b)?.let { it.city == city && (district == null || it.district == district) } == true }

    // ---------- 하위 기록: 쓴 돈 ----------

    data class KeywordSpend(
        val keyword: String,
        val count: Int,
        val total: Double,
        /** 한 기록에서 가장 큰 지출. */
        val largest: Double,
        /** "박" 항목 합(있으면 1박당). */
        val nights: Double,
        /** "인원" 항목 합(있으면 1인당). */
        val people: Double,
        /** "메뉴" 항목에서 가장 많이 나온 것. */
        val topMenu: Pair<String, Int>?,
    ) {
        val average: Double get() = if (count > 0) total / count else 0.0
    }

    data class DaySpend(val day: LocalDate, val byKeyword: Map<String, Double>) {
        val total: Double get() = byKeyword.values.sum()
    }

    data class PlaceSpend(val name: String, val total: Double, val count: Int, val latestId: String)

    data class Spend(
        val code: String,
        val unit: String,
        val total: Double,
        /** 다른 통화 합계(환산하지 않고 따로). */
        val others: List<Money>,
        val byKeyword: List<KeywordSpend>,
        val byDay: List<DaySpend>,
        val places: List<PlaceSpend>,
    )

    /** 하위 기록의 쓴 돈. 가장 많이 쓴 통화를 주 통화로, 나머지는 [Spend.others]. */
    fun spend(records: List<GraphBlock>, zone: ZoneId = ZoneId.systemDefault()): Spend {
        val totals = records.flatMap { money(it) }.groupBy { it.code }.mapValues { (_, v) -> v.sumOf { it.amount } }
        val code = totals.maxByOrNull { it.value }?.key ?: "KRW"
        fun of(b: GraphBlock) = money(b).filter { it.code == code }.sumOf { it.amount }
        val byKw = records.groupBy { it.keyword }.map { (kw, list) ->
            val amounts = list.map { of(it) }
            val menu = list.flatMap { wordsOf(it, "메뉴") }.groupingBy { it }.eachCount().entries
                .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).firstOrNull()?.let { it.key to it.value }
            KeywordSpend(
                keyword = kw,
                count = list.size,
                total = amounts.sum(),
                largest = amounts.maxOrNull() ?: 0.0,
                nights = list.sumOf { numberOf(it, "박") ?: 0.0 },
                people = list.sumOf { numberOf(it, "인원") ?: 0.0 },
                topMenu = menu,
            )
        }.sortedWith(compareByDescending<KeywordSpend> { it.total }.thenByDescending { it.count }.thenBy { it.keyword })
        val byDay = records.groupBy { day(it.createdAt, zone) }.toSortedMap().map { (d, list) ->
            DaySpend(d, list.groupBy { it.keyword }.mapValues { (_, l) -> l.sumOf { of(it) } })
        }
        val places = records.mapNotNull { b -> placeName(b)?.let { it to b } }.groupBy({ it.first }, { it.second })
            .map { (name, list) -> PlaceSpend(name, list.sumOf { of(it) }, list.size, list.maxBy { it.createdAt }.id) }
            .sortedWith(compareByDescending<PlaceSpend> { it.total }.thenByDescending { it.count }.thenBy { it.name })
        return Spend(
            code = code,
            unit = unitOf(code),
            total = totals[code] ?: 0.0,
            others = totals.filterKeys { it != code }.map { (c, v) -> Money(c, unitOf(c), v) }.sortedByDescending { it.amount },
            byKeyword = byKw,
            byDay = byDay,
            places = places,
        )
    }

    // ---------- 타이틀 비교 ----------

    data class TitleCount(val title: String, val count: Int, val latestId: String)

    /** 많이 기록한 타이틀 순(같으면 이름순). */
    fun titleRanking(records: List<GraphBlock>): List<TitleCount> =
        records.groupBy { ConnectionGraph.normalize(it.title) }.values
            .map { l -> TitleCount(l.maxBy { it.createdAt }.title, l.size, l.maxBy { it.createdAt }.id) }
            .sortedWith(compareByDescending<TitleCount> { it.count }.thenBy { ConnectionGraph.normalize(it.title) })

    data class NumericKey(val key: String, val kind: String, val unit: String)

    /** 비교할 숫자 항목(많이 쓴 순). 통화는 코드가 같은 것끼리. */
    fun numericKeys(records: List<GraphBlock>): List<NumericKey> =
        records.flatMap { b ->
            b.wire.mapNotNull { f ->
                val kind = GraphWire.kindOf(f)
                val key = (f["key"] as? String)?.trim().orEmpty()
                if (kind !in NUMERIC || key.isEmpty() || f["value"] !is Number) null
                else NumericKey(key, kind, when (kind) { "percent" -> "%"; "money" -> unitOf(GraphWire.moneyCode(f)); else -> "" })
            }.distinct()
        }.groupingBy { it }.eachCount().entries.sortedWith(compareByDescending<Map.Entry<NumericKey, Int>> { it.value }.thenBy { it.key.key }).map { it.key }

    data class TitleRow(val title: String, val latestId: String, val count: Int, val average: Double, val min: Double, val max: Double, val total: Double)

    /** 타이틀별 [key] 평균·범위·합계(평균 높은 순). 값이 없는 타이틀은 뺀다. */
    fun compare(records: List<GraphBlock>, key: NumericKey): List<TitleRow> =
        records.groupBy { ConnectionGraph.normalize(it.title) }.values.mapNotNull { l ->
            val vs = l.mapNotNull { b -> b.wire.firstOrNull { (it["key"] as? String)?.trim() == key.key && GraphWire.kindOf(it) == key.kind && (key.kind != "money" || unitOf(GraphWire.moneyCode(it)) == key.unit) }?.let { (it["value"] as? Number)?.toDouble() } }
            if (vs.isEmpty()) null else {
                val latest = l.maxBy { it.createdAt }
                TitleRow(latest.title, latest.id, vs.size, vs.average(), vs.min(), vs.max(), vs.sum())
            }
        }.sortedWith(compareByDescending<TitleRow> { it.average }.thenBy { it.title })
}
