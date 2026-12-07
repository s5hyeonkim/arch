package com.arch.sns.core.domain.graph

/**
 * 확장자 칩(2026-12-07): 분류를 파일의 확장자처럼. 기록 아래(폴더 안)에 든 기록을 분류마다 세어 칩으로,
 * 많은 분류부터(같으면 먼저 나온 분류부터). 궤도 위 칩과 아래 목록이 쓴다.
 */
object KindChips {
    data class Chip(val keyword: String, val count: Int)

    fun of(items: List<RecordPath.Group>): List<Chip> {
        val first = mutableMapOf<String, Int>()
        items.forEachIndexed { i, g -> first.putIfAbsent(g.latest.keyword, i) }
        return items.groupingBy { it.latest.keyword }.eachCount()
            .map { (k, n) -> Chip(k, n) }
            .sortedWith(compareByDescending<Chip> { it.count }.thenBy { first[it.keyword] ?: 0 })
    }

    /** 분류마다 묶은 목록(칩 순서), 묶음 안은 원래 순서. */
    fun grouped(items: List<RecordPath.Group>): List<Pair<Chip, List<RecordPath.Group>>> {
        val by = items.groupBy { it.latest.keyword }
        return of(items).map { c -> c to by[c.keyword].orEmpty() }
    }

    /** [keyword] 분류만 남긴 원래 순서의 자리 번호. null이면 전부. */
    fun indices(items: List<RecordPath.Group>, keyword: String?): List<Int> =
        if (keyword == null) items.indices.toList() else items.indices.filter { items[it].latest.keyword == keyword }
}
