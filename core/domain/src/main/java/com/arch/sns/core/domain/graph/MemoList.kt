package com.arch.sns.core.domain.graph

/**
 * 연결 화면 목록 보기(2026-11-16, 명세 "연결 화면 · 목록 보기"). 메모 앱처럼 최근 고친 순으로 기록을 한 줄씩.
 * 같은 기록은 한 줄(가장 최근 기록, ×N), 고친 시각은 같은 기록 중 가장 늦은 것.
 */
object MemoList {
    /** [path]는 맨 위부터 상위 타이틀(가까운 3단계까지), [touchedAt]은 같은 기록 중 가장 늦게 고친 시각. */
    data class Row(val block: GraphBlock, val count: Int, val path: List<String>, val touchedAt: Long)

    /** [ids]는 보일 기록(지금 탭), null이면 모두. */
    fun rows(graph: ConnectionGraph, ids: Set<String>? = null): List<Row> {
        val groups = LinkedHashMap<String, MutableList<GraphBlock>>()
        for (b in graph.blocks) {
            if (ids != null && b.id !in ids) continue
            groups.getOrPut(graph.repOf(b.id)) { mutableListOf() } += b
        }
        return groups.mapNotNull { (rep, list) ->
            val b = graph.byId[rep] ?: return@mapNotNull null
            val touched = list.maxOf { maxOf(it.updatedAt, it.createdAt) }
            Row(b, list.size, graph.ancestors(b, 3).reversed().map { it.title }, touched)
        }.sortedWith(compareByDescending<Row> { it.touchedAt }.thenBy { it.block.id })
    }
}
