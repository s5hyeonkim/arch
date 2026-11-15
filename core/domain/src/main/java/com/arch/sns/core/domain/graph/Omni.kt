package com.arch.sns.core.domain.graph

/**
 * 연결 화면 아래 입력줄(명세 "연결 화면 · 입력줄"). 친 말로 기록을 찾는다.
 *
 * 순서: 지금 기록 모음에서 타이틀·분류가 맞는 것(똑같음 > 앞이 같음 > 들어 있음) → 그중 최근 쓴 순 → 다른 기록 모음 → 항목에만 들어 있는 것.
 * 같은 기록은 한 줄(가장 최근 기록, ×N).
 */
object Omni {
    /** 한 줄. [block]은 같은 기록 중 가장 최근 것, [count]는 같은 기록 수, [score]는 3 똑같음 · 2 앞이 같음 · 1 들어 있음 · 0 항목에만. */
    data class Row(val block: GraphBlock, val count: Int, val score: Int, val here: Boolean)

    /** [here] 지금 기록 모음, [far] 다른 기록 모음, [values] 항목에만 들어 있는 것. 탭이 "전체"면 [far]는 비어 있다. */
    data class Result(val here: List<Row>, val far: List<Row>, val values: List<Row>) {
        val isEmpty: Boolean get() = here.isEmpty() && far.isEmpty() && values.isEmpty()
        /** 엔터를 치면 여는 줄. */
        val first: Row? get() = here.firstOrNull() ?: far.firstOrNull() ?: values.firstOrNull()
    }

    const val HERE_MAX = 5
    const val FAR_MAX = 4
    const val VALUES_MAX = 3
    const val RECENT_MAX = 5

    /** [tab]은 지금 기록 모음의 기록 id들(전체 보기면 null). */
    fun search(graph: ConnectionGraph, query: String, tab: Set<String>? = null): Result {
        val n = ConnectionGraph.normalize(query)
        if (n.isEmpty()) return Result(emptyList(), emptyList(), emptyList())
        val best = HashMap<String, Int>()
        for (b in graph.blocks) {
            val s = score(b, n)
            if (s < 0) continue
            val rep = graph.repOf(b.id)
            if ((best[rep] ?: -1) < s) best[rep] = s
        }
        val rows = best.mapNotNull { (id, s) ->
            val b = graph.byId[id] ?: return@mapNotNull null
            Row(b, graph.recordCount(b), s, tab == null || id in tab)
        }
        val order = compareByDescending<Row> { it.score }.thenByDescending { it.block.createdAt }.thenBy { it.block.id }
        val named = rows.filter { it.score > 0 }
        return Result(
            here = named.filter { it.here }.sortedWith(order).take(HERE_MAX),
            far = named.filter { !it.here }.sortedWith(order).take(FAR_MAX),
            values = rows.filter { it.score == 0 }.sortedWith(order).take(VALUES_MAX),
        )
    }

    /** 3 똑같음, 2 앞이 같음, 1 들어 있음(타이틀이나 분류), 0 항목 이름·값에만, -1 없음. */
    fun score(b: GraphBlock, n: String): Int {
        var s = -1
        for (x in listOf(ConnectionGraph.normalize(b.title), ConnectionGraph.normalize(b.keyword))) {
            s = maxOf(s, when { x == n -> 3; x.startsWith(n) -> 2; x.contains(n) -> 1; else -> -1 })
        }
        if (s < 0 && b.fields.any { ConnectionGraph.normalize(it.text).contains(n) || ConnectionGraph.normalize(it.key).contains(n) }) s = 0
        return s
    }

    /** 최근 검색어에 더하기: 맨 앞, 같은 말은 한 번, [RECENT_MAX]개까지. */
    fun addRecent(list: List<String>, q: String): List<String> {
        val t = q.trim()
        if (t.isEmpty()) return list
        return (listOf(t) + list.filter { it != t }).take(RECENT_MAX)
    }
}
