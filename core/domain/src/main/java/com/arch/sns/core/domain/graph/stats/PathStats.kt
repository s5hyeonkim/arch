package com.arch.sns.core.domain.graph.stats

import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.GraphWire
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * 길 찾기 통계(2026-11-16, 명세 "통계 화면", "이 기록 탭"). 두 탭:
 * - 하위 기록: **같은 기록의 모든 회차** 아래 **손자까지**(자기 제외)를 모아 분류마다 묶고, 같은 이름 항목마다 한 문장(2026-11-18).
 *   통계에 넣는 날짜는 [statsAt](기록 시간·언제). [from]·[to]로 걸러도 되고, 없으면 전부.
 * - 이 기록: 고른 회차의 항목을 형제(같은 상위 아래 같은 분류)와 지난번 회차에 견준다.
 * 평균, 비율, "N개 중"은 **그 항목이 있는 기록끼리만** 센다.
 */
object PathStats {
    /** 통계에 쓰는 날짜(밀리초). 앱이 `recordedAt`을 [GraphBlock.createdAt]에 두므로 그 값을 쓴다. */
    fun statsAt(b: GraphBlock): Long = b.createdAt

    /** 같은 기록 회차들(없으면 [instance]만). */
    private fun parentSet(graph: ConnectionGraph, instance: GraphBlock): List<GraphBlock> =
        graph.sameRecords(instance).ifEmpty { listOf(instance) }

    /**
     * 같은 기록 회차들 아래 모든 하위(손자 포함, 자기·회차 자신은 제외). [from]·[to]는 [statsAt] 구간(포함).
     */
    fun descendants(
        graph: ConnectionGraph,
        instance: GraphBlock,
        from: Long? = null,
        to: Long? = null,
    ): List<GraphBlock> {
        val seen = HashSet<String>()
        val out = mutableListOf<GraphBlock>()
        fun walk(id: String) {
            for (c in graph.children[id].orEmpty()) {
                if (!seen.add(c.id)) continue
                if ((from == null || statsAt(c) >= from) && (to == null || statsAt(c) <= to)) out += c
                walk(c.id)
            }
        }
        parentSet(graph, instance).forEach { walk(it.id) }
        return out
    }

    /**
     * 통계 버튼을 보일까: 같은 기록 2회 이상, 형제 2곳 이상, 또는 하위(손자 포함) 같은 분류 2개 이상.
     * 열어도 "2개부터…"만 나오는 빈 화면을 줄인다(2026-11-18).
     */
    fun worthOpening(graph: ConnectionGraph, instance: GraphBlock): Boolean {
        if (graph.sameRecords(instance).size >= 2) return true
        if (siblings(graph, instance).size >= 2) return true
        // 분류가 달라도 하위가 둘 이상이면(2026-11-30, `모두` 보기).
        return descendants(graph, instance).size >= 2
    }
    /** 순위 막대 하나. [rank]는 1부터. */
    data class Bar(val rank: Int, val title: String, val value: Double, val text: String, val keyword: String? = null, /** 상위 이름(12-08): 줄들이 여러 상위에서 왔을 때만. */ val sub: String? = null)

    /** 분류끼리 견준 막대 하나(2026-11-30): 그 분류의 평균(체크면 비율)과 글자. */
    data class CatBar(val keyword: String, val value: Double, val text: String, val count: Int)

    /**
     * 하위 기록 카드의 한 줄. [compared]는 그 항목이 있는 기록 수(`4개 비교`), [sentence]는 문장, [note]는 뒤의 괄호 글(없으면 null).
     * [ratio]가 있으면 가는 비율 막대, [bars]가 있으면 큰 값부터 5개 순위 막대와 [average] 눈금([averageText]).
     */
    data class Line(
        val key: String,
        val compared: Int,
        val sentence: String,
        val note: String? = null,
        val ratio: Double? = null,
        val bars: List<Bar> = emptyList(),
        val max: Double = 0.0,
        val average: Double? = null,
        val averageText: String? = null,
        /** 선택 칸(2026-11-19): 옵션마다 고른 기록 수와 비율(그 항목이 있는 기록 중), 옵션 색. 많은 것부터 6개까지. */
        val shares: List<Share> = emptyList(),
        /** 분류끼리 견주기(2026-11-30, `모두` 보기): 분류마다 막대, 큰 것부터. */
        val cats: List<CatBar> = emptyList(),
    )

    /** 선택 칸 옵션 하나의 몫. [color]는 옵션 색 `#RRGGBB`. */
    data class Share(val name: String, val count: Int, val ratio: Double, val color: String)

    /** 하위 기록 거르기(2026-11-19): 선택 칸 [key]에서 [value]를 고른 기록만. */
    data class Filter(val key: String, val value: String)

    /**
     * 거를 수 있는 선택·리스트 칸: 이름과, 하위 기록에서 실제로 고른 옵션(옵션 순서, 색). 고른 값이 둘 이상인 칸만.
     * 리스트(2026-11-30)는 항목 하나하나가 옵션: 많이 든 것부터 [LIST_MAX]개까지, 색은 차례 색.
     */
    data class FilterField(val key: String, val options: List<Pair<String, String>>)

    const val LIST_MAX = 12

    fun filterFields(graph: ConnectionGraph, instance: GraphBlock): List<FilterField> {
        val ds = descendants(graph, instance)
        return choiceFilterFields(graph, instance, ds) + listFilterFields(ds)
    }

    private fun listFilterFields(ds: List<GraphBlock>): List<FilterField> {
        val keys = ds.flatMap { b -> b.wire.filter { GraphWire.kindOf(it) == "items" }.mapNotNull { it["key"] as? String } }.distinct()
        return keys.mapNotNull { key ->
            val counts = ds.flatMap { b ->
                b.wire.firstOrNull { it["key"] == key && GraphWire.kindOf(it) == "items" }
                    ?.let { com.arch.sns.core.domain.graph.RecordTable.filterValues(it) }.orEmpty()
            }.groupingBy { it }.eachCount()
            if (counts.size < 2) return@mapNotNull null
            val ordered = counts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .take(LIST_MAX).map { it.key }
            FilterField(key, ordered.mapIndexed { i, o -> o to com.arch.sns.core.domain.graph.OptionColors.defaultFor(i) })
        }
    }

    private fun choiceFilterFields(graph: ConnectionGraph, instance: GraphBlock, ds: List<GraphBlock>): List<FilterField> {
        val keys = (com.arch.sns.core.domain.graph.ScopeFields.inheritedDefs(graph, instance).mapNotNull { it.second["key"] as? String } +
            ds.flatMap { b -> b.wire.filter { GraphWire.kindOf(it) in com.arch.sns.core.domain.graph.ScopeFields.choiceKinds }.mapNotNull { it["key"] as? String } }).distinct()
        return keys.mapNotNull { key ->
            val picked = ds.flatMap { b -> b.wire.firstOrNull { it["key"] == key && GraphWire.kindOf(it) in com.arch.sns.core.domain.graph.ScopeFields.choiceKinds }?.let { com.arch.sns.core.domain.graph.ScopeFields.picked(it) }.orEmpty() }.toSet()
            if (picked.size < 2) return@mapNotNull null
            val def = ds.firstOrNull { b -> b.wire.any { it["key"] == key } }?.let { com.arch.sns.core.domain.graph.ScopeFields.defFor(graph, it, key) }
            val opts = def?.let { GraphWire.optionsOf(it) }.orEmpty()
            val ordered = opts.filter { it in picked } + picked.filter { it !in opts }.sorted()
            FilterField(key, ordered.map { o -> o to (def?.let { GraphWire.optionColor(it, o, opts.indexOf(o).let { i -> if (i < 0) opts.size else i }) } ?: com.arch.sns.core.domain.graph.OptionColors.defaultFor(0)) })
        }
    }

    /** [filter]에 맞는 기록인가. */
    fun matches(b: GraphBlock, filter: Filter?): Boolean = filter == null ||
        b.wire.firstOrNull { it["key"] == filter.key && GraphWire.kindOf(it) in com.arch.sns.core.domain.graph.RecordTable.filterKinds }
            ?.let { filter.value in com.arch.sns.core.domain.graph.RecordTable.filterValues(it) } == true

    /** 하위 기록 카드: 분류 하나. [single]이면 기록이 하나뿐이라 줄 대신 "2개부터 통계가 보여요". */
    data class Card(val keyword: String, val count: Int, val lines: List<Line>, val singleTitle: String?)

    /** 이 기록 탭의 한 줄. [valueText]는 큰 값, [compare]는 형제와 견준 말, [previous]는 지난번과 견준 말. */
    data class Compare(
        val key: String,
        val valueText: String,
        val unit: String,
        val compare: String?,
        /** 위/아래(높음 +1, 낮음 -1, 같음이나 순위는 0): 색을 고른다. */
        val direction: Int = 0,
        val range: Range? = null,
        val checkRatio: Double? = null,
        val previous: String?,
        /** 체크 칸이면 이 기록 값(2026-11-20): 화면은 [valueText] 글자 대신 체크 상자로 그린다. */
        val check: Boolean? = null,
    )

    /** 범위 막대: 형제 값들, 평균, 이 기록 값, 양 끝과 평균 글자. */
    data class Range(val values: List<Double>, val min: Double, val max: Double, val average: Double, val me: Double, val minText: String, val maxText: String, val averageText: String)

    /** 이 기록 탭: 카드 머리 `종로 맛집`([where])과 `3곳과 비교`([siblings], 2 미만이면 머리 없음). */
    data class CompareCard(val where: String, val siblings: Int, val lines: List<Compare>)

    // ---- 글자 ----

    /** 받침이 있으면 [a], 없으면 [b]를 붙인다(은/는, 이/가). 한글이 아니면 [b]. */
    fun josa(word: String, a: String, b: String): String {
        val c = word.trim().lastOrNull() ?: return word + b
        val has = c in '가'..'힣' && (c - '가') % 28 != 0
        return word + if (has) a else b
    }

    private fun pct(r: Double) = "${(r * 100).roundToLong()}%"

    private fun plain(x: Double): String {
        val r = Math.round(x * 10) / 10.0
        return if (r == Math.floor(r)) String.format(java.util.Locale.US, "%,d", r.toLong()) else String.format(java.util.Locale.US, "%,.1f", r)
    }

    /** 숫자 글자: 원은 원 단위 반올림과 `원`, 다른 통화는 코드, 백분율은 `%`, 점수는 `점`. */
    fun format(x: Double, kind: String, code: String = "KRW"): String = when (kind) {
        "money" -> if (code == "KRW") String.format(java.util.Locale.US, "%,d원", x.roundToLong()) else "${plain(x)} $code"
        "percent" -> "${plain(x)}%"
        "score" -> "${plain(x)}점"
        else -> plain(x)
    }

    // ---- 값 꺼내기 ----

    private data class Cell(val block: GraphBlock, val raw: Any?, val kind: String, val code: String)

    private fun cells(blocks: List<GraphBlock>, key: String, kind: String): List<Cell> = blocks.mapNotNull { b ->
        val f = b.wire.firstOrNull { it["key"] == key && GraphWire.kindOf(it) == kind } ?: return@mapNotNull null
        val v = f["value"]
        val empty = v == null || (v is String && v.isBlank()) || (v is List<*> && v.isEmpty())
        if (empty) null else Cell(b, v, kind, GraphWire.moneyCode(f))
    }

    private val skip = setOf("parent", "block", "table", "url", "date", "")

    /** 기록들에 나온 항목(이름과 자료형), 처음 나온 순서. */
    private fun keys(blocks: List<GraphBlock>): List<Pair<String, String>> {
        val out = LinkedHashSet<Pair<String, String>>()
        for (b in blocks) for (f in b.wire) {
            val kind = GraphWire.kindOf(f)
            val key = f["key"] as? String ?: continue
            if (kind !in skip) out += key to kind
        }
        return out.toList()
    }

    /** 글자 칸이어도 주소로 보는 이름(2026-11-30). */
    private val addressKeys = setOf("주소", "장소", "위치", "가게 주소")

    /** 자주 방문한 곳: 이름마다 횟수, 많은 곳부터 5곳 막대. 겹치는 곳이 없으면(모두 한 번) 문장 없이 막대만. */
    private fun visitLine(key: String, n: Int, names: List<String>): Line? {
        if (names.isEmpty()) return null
        val counts = names.groupingBy { it }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        val top = counts.first()
        val bars = counts.take(5).mapIndexed { i, e -> Bar(i + 1, e.key, e.value.toDouble(), "${e.value}회") }
        val sentence = if (top.value >= 2) "자주 방문한 곳은 ${top.key}입니다." else "방문한 곳 ${counts.size}곳"
        return Line(key, n, sentence, bars = bars, max = top.value.toDouble())
    }

    private fun placeName(v: Any?): String? = ((v as? Map<*, *>)?.get("name") as? String)?.trim()?.takeIf { it.isNotEmpty() }

    private fun <T> top(values: List<T>): Pair<T, Int>? =
        values.groupingBy { it }.eachCount().entries.maxByOrNull { it.value }?.let { it.key to it.value }

    // ---- 상위 이름 (12-08) ----

    /**
     * 기록들이 **둘 이상의 상위**에서 왔으면 기록(대표 id)마다 상위 타이틀. 한 상위뿐이면 빈 맵(이름만 보여도 됨).
     * 상위가 없는 기록은 이름표 없음.
     */
    fun parentLabels(graph: ConnectionGraph, blocks: List<GraphBlock>): Map<String, String> {
        val parents = blocks.associate { b -> graph.repOf(b.id) to graph.parentOf(b) }
        if (parents.values.mapNotNull { it?.let { p -> graph.repOf(p.id) } }.distinct().size < 2) return emptyMap()
        return parents.mapNotNull { (id, p) -> p?.title?.takeIf { it.isNotBlank() }?.let { id to it } }.toMap()
    }

    // ---- 분류 통계 (12-08) ----

    /** 분류 고르기 한 줄: 분류와 그 분류 기록 수(같은 기록은 하나로). 많은 분류부터. */
    data class KindCount(val keyword: String, val count: Int)

    fun kinds(graph: ConnectionGraph): List<KindCount> =
        graph.blocks.filter { it.keyword.isNotBlank() }.groupBy { it.keyword }
            .map { (k, list) -> KindCount(k, list.map { graph.repOf(it.id) }.distinct().size) }
            .sortedWith(compareByDescending<KindCount> { it.count }.thenBy { it.keyword })

    /**
     * 분류 통계의 기록 모음: [keyword] 기록 전부(어느 폴더에 있든)에서 **잎**을 모은다.
     * 하위가 없는 [keyword] 기록은 자기 자신이 잎. 하위가 있으면 그 아래 잎(손자까지 모두). 겹치면 한 번.
     */
    fun kindLeaves(graph: ConnectionGraph, keyword: String): List<GraphBlock> {
        val seen = HashSet<String>()
        val out = ArrayList<GraphBlock>()
        fun walk(b: GraphBlock) {
            val kids = graph.children[b.id].orEmpty()
            if (kids.isEmpty()) { if (seen.add(b.id)) out += b; return }
            kids.forEach(::walk)
        }
        graph.blocks.filter { it.keyword == keyword }.forEach(::walk)
        return out
    }

    /** 분류 통계 카드들: [kindLeaves]를 분류마다 묶는다(하위 기록 탭과 같은 카드). */
    fun kindCards(graph: ConnectionGraph, keyword: String): List<Card> = cardsOf(graph, kindLeaves(graph, keyword))

    /** 분류 통계 `모두` 카드. */
    fun kindAllCard(graph: ConnectionGraph, keyword: String): Card? = allCardOf(graph, kindLeaves(graph, keyword))

    // ---- 하위 기록 탭 ----

    /**
     * 같은 기록([instance]와 회차들) 아래 **손자까지**를 분류마다 묶은 카드들(기록 많은 분류부터).
     * [from]·[to]가 있으면 [statsAt]이 그 안인 기록만(둘 다 포함).
     */
    fun childCards(
        graph: ConnectionGraph,
        instance: GraphBlock,
        from: Long? = null,
        to: Long? = null,
        filter: Filter? = null,
    ): List<Card> = cardsOf(graph, descendants(graph, instance, from, to).filter { matches(it, filter) })

    /** 기록들을 분류마다 묶은 카드(기록 많은 분류부터). */
    fun cardsOf(graph: ConnectionGraph, blocks: List<GraphBlock>): List<Card> =
        blocks
            .groupBy { it.keyword }
            .entries.sortedByDescending { it.value.size }
            .map { (kw, list) ->
                if (list.size < 2) Card(kw, list.size, emptyList(), list.first().title)
                else Card(kw, list.size, lines(graph, list.sortedBy { statsAt(it) }), null)
            }

    /** 같은 분류 기록들([records], 오래된 것부터)의 항목마다 한 줄. 말할 것이 없는 항목은 뺀다. 맨 앞에 [scoreAverageLine](있으면). */
    fun lines(graph: ConnectionGraph, records: List<GraphBlock>): List<Line> = listOfNotNull(scoreAverageLine(graph, records)) + fieldLines(graph, records)

    const val SCORE_AVG_KEY = "평균 점수"

    /**
     * 평균 점수(12-09): 점수 항목이 둘 이상인 기록(예: 가게 기록에 메뉴마다 점수)은 그 점수들의 평균으로 기록끼리 순위.
     * 만점이 가장 흔한 것과 같은 점수만 센다. 같은 기록은 가장 최근 회차. 소수점 첫째 자리(`4.0점`). 기록 둘 이상일 때만.
     */
    fun scoreAverageLine(graph: ConnectionGraph, records: List<GraphBlock>): Line? {
        fun scores(b: GraphBlock) = b.wire.filter { GraphWire.kindOf(it) == "score" && it["value"] is Number }
        val maxOf = records.flatMap { scores(it) }.groupingBy { GraphWire.typeInt(it, "max") ?: 5 }.eachCount().maxByOrNull { it.value }?.key ?: return null
        val latest = LinkedHashMap<String, Pair<GraphBlock, Double>>()
        for (b in records) {
            val vs = scores(b).filter { (GraphWire.typeInt(it, "max") ?: 5) == maxOf }.map { (it["value"] as Number).toDouble() }
            if (vs.size >= 2) latest[graph.repOf(b.id)] = b to vs.average()
        }
        if (latest.size < 2) return null
        val one = { x: Double -> String.format(java.util.Locale.US, "%.1f점", Math.round(x * 10) / 10.0) }
        val subOf = parentLabels(graph, latest.values.map { it.first })
        val sorted = latest.entries.sortedByDescending { it.value.second }
        val bars = sorted.take(5).mapIndexed { i, e -> Bar(i + 1, e.value.first.title, e.value.second, one(e.value.second), e.value.first.keyword, subOf[e.key]) }
        val avg = latest.values.map { it.second }.average()
        val top = sorted.first().value
        return Line(
            SCORE_AVG_KEY, latest.size,
            "평균 점수는 ${josa(top.first.title, "이", "가")} ${one(top.second)}으로 가장 높아요.",
            bars = bars, max = maxOf.toDouble(), average = avg, averageText = "평균 ${one(avg)}",
        )
    }

    private fun fieldLines(graph: ConnectionGraph, records: List<GraphBlock>): List<Line> = keys(records).flatMap { (key, kind) ->
        val all = cells(records, key, kind)
        // 통화는 통화마다 한 줄(2026-11-30): 원·엔이 섞이면 `가격(원)`, `가격(엔)`.
        if (kind == "money") {
            val byCode = all.groupBy { it.code }
            if (byCode.size > 1) return@flatMap byCode.entries.sortedByDescending { it.value.size }
                .mapNotNull { (code, cs) -> lineOf(graph, records, "$key(${unitOf(code)})", key, kind, cs) }
        }
        listOfNotNull(lineOf(graph, records, key, key, kind, all))
    }

    private fun unitOf(code: String) = GraphWire.moneyCodes.firstOrNull { it.first == code }?.second ?: code

    private fun lineOf(graph: ConnectionGraph, records: List<GraphBlock>, label: String, key: String, kind: String, cs: List<Cell>): Line? {
        if (cs.isEmpty()) return null
        val n = cs.size
        return lineBody(graph, records, label, key, kind, cs, n)
    }

    private fun lineBody(graph: ConnectionGraph, records: List<GraphBlock>, key: String, fieldKey: String, kind: String, cs: List<Cell>, n: Int): Line? = run {
        when (kind) {
            "check" -> {
                val y = cs.count { it.raw == true }
                // 체크 문장(12-09): `네인 기록` 대신 항목 이름으로.
                Line(key, n, "${josa(key, "은", "는")} 총 ${n}개 중 ${y}개입니다.", "${y}개 / ${pct(y.toDouble() / n)}", ratio = y.toDouble() / n)
            }
            "items" -> {
                val (t, c) = top(cs.flatMap { (it.raw as? List<*>).orEmpty().mapNotNull { x -> (x as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } } }) ?: return@run null
                Line(key, n, "자주 작성된 건 ${t}입니다.", "${c}회 / ${pct(c.toDouble() / n)}", ratio = c.toDouble() / n)
            }
            // 선택 칸(2026-11-19): 자주 고른 옵션 문장 + 옵션마다 몫 막대(옵션 색).
            "choice", "choices" -> {
                val picks = cs.map { c -> com.arch.sns.core.domain.graph.ScopeFields.picked(mapOf("value" to c.raw)) }
                val counts = picks.flatten().groupingBy { it }.eachCount()
                if (counts.isEmpty()) return@run null
                val def = com.arch.sns.core.domain.graph.ScopeFields.defFor(graph, records.last(), fieldKey)
                val opts = def?.let { GraphWire.optionsOf(it) }.orEmpty()
                val sorted = counts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { opts.indexOf(it.key).let { i -> if (i < 0) Int.MAX_VALUE else i } }.thenBy { it.key })
                val (t, c) = sorted.first().let { it.key to it.value }
                val shares = sorted.take(6).map { e ->
                    val i = opts.indexOf(e.key).let { if (it < 0) opts.size else it }
                    Share(e.key, e.value, e.value.toDouble() / n, def?.let { GraphWire.optionColor(it, e.key, i) } ?: com.arch.sns.core.domain.graph.OptionColors.defaultFor(i))
                }
                Line(key, n, "자주 고른 건 ${t}입니다.", "${c}회 / ${pct(c.toDouble() / n)}", shares = shares)
            }
            // 장소·주소(2026-11-30): `자주 방문한 곳` 순위 막대(방문 횟수, 5곳까지).
            "place" -> visitLine(key, n, cs.mapNotNull { placeName(it.raw) })
            "money", "number", "percent", "score" -> {
                val nums = cs.mapNotNull { c -> (c.raw as? Number)?.toDouble()?.let { c to it } }
                if (nums.isEmpty()) return@run null
                val code = nums.first().first.code
                val sum = nums.sumOf { it.second }
                val avg = sum / nums.size
                val f = { x: Double -> format(x, kind, code) }
                // 같은 기록은 막대 하나(가장 최근 회차). records가 오래된 것부터라 뒤의 것이 남는다.
                val latest = LinkedHashMap<String, Pair<String, Double>>()
                for ((c, v) in nums) latest[graph.repOf(c.block.id)] = c.block.title to v
                val kwOf = nums.associate { (c, _) -> graph.repOf(c.block.id) to c.block.keyword }
                // 상위 이름(12-08): 막대들이 여러 상위에서 왔으면 줄마다 어느 상위(집)인지.
                val subOf = parentLabels(graph, nums.map { it.first.block })
                val sortedE = latest.entries.sortedByDescending { it.value.second }.take(5)
                val sorted = sortedE.map { it.value }
                val bars = sortedE.mapIndexed { i, e -> Bar(i + 1, e.value.first, e.value.second, f(e.value.second), kwOf[e.key], subOf[e.key]) }
                val max = if (kind == "score") maxOf(5.0, sorted.first().second) else sorted.first().second
                // 점수·백분율은 더해도 뜻이 없어 평균만(12-09).
                val sentence = if (kind == "score" || kind == "percent") "평균은 ${f(avg)}입니다." else "총 합계는 ${f(sum)}, 평균은 ${f(avg)}입니다."
                Line(key, nums.size, sentence, bars = bars, max = max, average = avg, averageText = "평균 ${f(avg)}")
            }
            else -> if (key.trim() in addressKeys) visitLine(key, n, cs.mapNotNull { (it.raw as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }) else {
                // 글자: 겹치는 값이 있을 때만(모두 다른 글은 뺀다).
                val (t, c) = top(cs.mapNotNull { (it.raw as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }) ?: return@run null
                if (c < 2) null else Line(key, n, "자주 작성된 건 ${t}입니다.", "${c}회 / ${pct(c.toDouble() / n)}", ratio = c.toDouble() / n)
            }
        }
    }

    // ---- 모두 보기(2026-11-30) ----

    /** `모두` 보기의 숨김·기억 열쇠(분류 이름과 겹치지 않게). */
    const val ALL_KEY = "*모두"

    /**
     * 분류 상관없이 하위 전체 카드 하나(2026-11-30). [Card.keyword]는 빈 글자.
     * 줄 순서: 분류끼리 견준 줄([crossLines]) 먼저, 그다음 합친 항목 줄([lines], 같은 이름·자료형끼리, 통화는 통화마다).
     */
    fun allCard(graph: ConnectionGraph, instance: GraphBlock, filter: Filter? = null): Card? =
        allCardOf(graph, descendants(graph, instance).filter { matches(it, filter) })

    fun allCardOf(graph: ConnectionGraph, blocks: List<GraphBlock>): Card? {
        val records = blocks.sortedBy { statsAt(it) }
        if (records.isEmpty()) return null
        if (records.size < 2) return Card("", 1, emptyList(), records.first().title)
        val cross = crossLines(records)
        val crossKeys = cross.map { it.key }.toSet()
        return Card("", records.size, cross + lines(graph, records).filter { it.key !in crossKeys }, null)
    }

    /**
     * 분류끼리 견주기(2026-11-30): 같은 이름·자료형(통화면 같은 통화) 항목이 **분류 둘 이상**에 있을 때 한 줄.
     * 숫자·통화·백분율은 분류마다 평균 막대 + `숙소 평균이 맛집보다 4.1배 높아요.` + `합계 중 숙소 71%`,
     * 점수는 `점수는 맛집이 4.5점으로 가장 높아요.`, 체크는 분류마다 `네` 비율.
     */
    fun crossLines(records: List<GraphBlock>): List<Line> {
        val out = ArrayList<Line>()
        for ((key, kind) in keys(records)) {
            if (kind !in setOf("money", "number", "percent", "score", "check")) continue
            val all = cells(records, key, kind)
            val groups = if (kind == "money") all.groupBy { it.code } else mapOf("" to all)
            val multi = groups.size > 1
            for ((code, cs) in groups) {
                val byKw = cs.groupBy { it.block.keyword }
                if (byKw.size < 2) continue
                val label = if (multi) "$key(${unitOf(code)})" else key
                val line = if (kind == "check") {
                    val cats = byKw.map { (kw, l) -> val r = l.count { it.raw == true }.toDouble() / l.size; CatBar(kw, r, pct(r), l.size) }
                        .sortedWith(compareByDescending<CatBar> { it.value }.thenBy { it.keyword })
                    Line(label, cs.size, "${josa(key, "은", "는")} ${cats[0].keyword}에서 가장 자주 했어요.", cats = cats)
                } else {
                    val nums = byKw.mapValues { (_, l) -> l.mapNotNull { (it.raw as? Number)?.toDouble() } }.filterValues { it.isNotEmpty() }
                    if (nums.size < 2) continue
                    val f = { x: Double -> format(x, kind, code.ifEmpty { "KRW" }) }
                    val cats = nums.map { (kw, l) -> CatBar(kw, l.average(), f(l.average()), l.size) }
                        .sortedWith(compareByDescending<CatBar> { it.value }.thenBy { it.keyword })
                    val a = cats[0]
                    val b = cats[1]
                    val sentence = when {
                        kind == "score" -> "점수는 ${josa(a.keyword, "이", "가")} ${a.text}으로 가장 높아요."
                        b.value <= 0.0 -> "${a.keyword} 평균이 가장 높아요."
                        a.value / b.value >= 2.0 -> "${a.keyword} 평균이 ${b.keyword}보다 ${plain(a.value / b.value)}배 높아요."
                        a.value / b.value < 1.01 -> "${josa(a.keyword, "과", "와")} ${b.keyword} 평균이 비슷해요."
                        else -> "${a.keyword} 평균이 ${b.keyword}보다 ${((a.value / b.value - 1) * 100).roundToLong()}% 높아요."
                    }
                    val sums = nums.mapValues { it.value.sum() }
                    val total = sums.values.sum()
                    val note = if (kind != "score" && kind != "percent" && total > 0) {
                        val top = sums.maxBy { it.value }
                        "합계 중 ${top.key} ${pct(top.value / total)}"
                    } else null
                    Line(label, cs.size, sentence, note = note, cats = cats)
                }
                out += line
            }
        }
        return out
    }

    // ---- 이 기록 탭 ----

    /**
     * 형제: 같은 상위(같은 기록 묶음) 아래 같은 분류 기록. 같은 기록은 한 곳(가장 최근 회차)으로 세고, 지금 기록은 고른 회차 [instance].
     * 상위가 없으면 형제도 없다.
     */
    fun siblings(graph: ConnectionGraph, instance: GraphBlock): List<GraphBlock> {
        val parent = graph.parentOf(instance) ?: return emptyList()
        val parentRep = graph.repOf(parent.id)
        val mine = graph.repOf(instance.id)
        return graph.blocks.filter { b -> b.keyword == instance.keyword && graph.parentOf(b)?.let { graph.repOf(it.id) } == parentRep }
            .map { graph.repOf(it.id) }.distinct()
            .mapNotNull { if (it == mine) instance else graph.byId[it] }
    }

    fun compare(graph: ConnectionGraph, instance: GraphBlock): CompareCard {
        val sibs = siblings(graph, instance)
        val others = sibs.filter { it.id != instance.id }
        val history = graph.sameRecords(instance).ifEmpty { listOf(instance) }
        val prev = history.getOrNull(history.indexOfFirst { it.id == instance.id } - 1)
        val parent = graph.parentOf(instance)
        val where = if (parent != null) "${parent.title} ${instance.keyword}" else instance.keyword
        val out = mutableListOf<Compare>()
        for (f in instance.wire) {
            val key = f["key"] as? String ?: continue
            val kind = GraphWire.kindOf(f)
            val v = f["value"] ?: continue
            when (kind) {
                "money", "number", "percent", "score" -> {
                    val me = (v as? Number)?.toDouble() ?: continue
                    val code = GraphWire.moneyCode(f)
                    val fm = { x: Double -> format(x, kind, code) }
                    val ns = cells(sibs, key, kind).mapNotNull { (it.raw as? Number)?.toDouble() }
                    var cmp: String? = null
                    var dir = 0
                    var range: Range? = null
                    if (others.isNotEmpty() && ns.size > 1) {
                        val avg = ns.average()
                        if (kind == "score") {
                            val rank = ns.distinct().sortedDescending().indexOf(me) + 1
                            cmp = "$where ${ns.size}개 중 ${rank}위"
                        } else {
                            val d = me - avg
                            if (abs(d) < 1e-9) cmp = "$where 평균과 같아요"
                            else { dir = if (d > 0) 1 else -1; cmp = "$where 평균보다 ${fm(abs(d))} ${if (d > 0) "높아요" else "낮아요"}" }
                        }
                        range = Range(ns, ns.min(), ns.max(), avg, me, fm(ns.min()), fm(ns.max()), "평균 ${fm(avg)}")
                    }
                    val p = prev?.let { cells(listOf(it), key, kind).firstOrNull()?.raw as? Number }?.toDouble()
                    val previous = p?.let { x ->
                        val d = me - x
                        if (abs(d) < 1e-9) "지난번과 같아요" else "지난번 ${fm(x)}에서 ${fm(abs(d))} ${if (d > 0) "올랐어요" else "내렸어요"}"
                    }
                    if (cmp == null && previous == null) continue
                    val big = if (kind == "score") plain(me) else fm(me)
                    out += Compare(key, big, if (kind == "score") "/ ${GraphWire.typeInt(f, "max") ?: 5}" else "", cmp, dir, range, null, previous)
                }
                "check" -> {
                    val with = cells(sibs, key, kind)
                    val ys = with.count { it.raw == true }
                    val cmp = if (others.isNotEmpty() && with.size > 1) "$where ${with.size}개 중 ${ys}개가 네" else null
                    val pv = prev?.let { cells(listOf(it), key, kind).firstOrNull()?.raw as? Boolean }
                    val previous = pv?.let { "지난번에는 ${if (it) "네" else "아니요"}" }
                    if (cmp == null && previous == null) continue
                    out += Compare(key, if (v == true) "네" else "아니요", "", cmp, 0, null, if (cmp != null) ys.toDouble() / with.size else null, previous, check = v == true)
                }
            }
        }
        return CompareCard(where, sibs.size, out)
    }
}
