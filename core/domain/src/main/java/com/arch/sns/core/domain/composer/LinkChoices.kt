package com.arch.sns.core.domain.composer

import com.arch.sns.core.domain.graph.ConnectionGraph

/**
 * `@분류 타이틀`로 기록을 고를 때의 후보 정리(2026-11-16).
 * 같은 기록(분류·타이틀·상위가 같음)은 한 줄로 접고(가장 최근 것), 이름만 같고 상위가 다른 기록은 경로로 가려 보인다.
 */
object LinkChoices {
    private fun nameKey(b: BlockSummary) = b.keyword + "\u0000" + ConnectionGraph.normalize(b.title)

    /** 같은 기록을 하나로 접는다. 남는 것은 아카이브 번호가 가장 큰(가장 최근) 기록이고, 순서는 처음 나온 자리. */
    fun fold(list: List<BlockSummary>): List<BlockSummary> {
        val newest = LinkedHashMap<String, BlockSummary>()
        for (b in list) {
            val k = nameKey(b) + "\u0001" + (if (b.mine) b.parentId.orEmpty() else b.id.value)
            val prev = newest[k]
            if (prev == null || (b.archiveNo ?: -1) > (prev.archiveNo ?: -1)) newest[k] = b
        }
        val order = LinkedHashMap<String, Int>()
        list.forEachIndexed { i, b -> order.putIfAbsent(nameKey(b) + "\u0001" + (if (b.mine) b.parentId.orEmpty() else b.id.value), i) }
        return newest.entries.sortedBy { order[it.key] }.map { it.value }
    }

    /** 같은 이름(분류·타이틀)이 [all] 안에 다른 상위로도 있는가. */
    fun ambiguous(b: BlockSummary, all: List<BlockSummary>): Boolean =
        all.any { it.id != b.id && it.mine == b.mine && nameKey(it) == nameKey(b) && it.parentId != b.parentId }

    /** 후보 줄에 보일 타이틀. 같은 이름이 다른 상위에도 있으면 `종로 > 광장시장 빈대떡`, 상위가 없으면 `상위 없음 > …`. */
    fun label(b: BlockSummary, all: List<BlockSummary>): String =
        if (ambiguous(b, all)) "${b.parentTitle ?: "상위 없음"} > ${b.title}" else b.title
}
