package com.arch.sns.core.domain.graph

/**
 * 상위·하위 단계 한도(2026-11-14). 맨 위 기록이 1단계, 8단계까지. CSV 계층(8단계)과 같고, 서버(MAX_DEPTH)도 같은 값으로 막는다.
 */
object GraphDepth {
    const val MAX = 8

    /** [parentId] 아래에 둘 기록의 단계. 상위가 없으면 1. */
    fun depthUnder(graph: ConnectionGraph, parentId: String?): Int {
        val parent = parentId?.let { graph.byId[it] } ?: return 1
        return graph.ancestors(parent, max = MAX + 2).size + 2
    }

    /** [blockId]부터 가장 깊은 하위까지 단계 수(자기만 있으면 1). */
    fun heightOf(graph: ConnectionGraph, blockId: String): Int {
        val seen = hashSetOf(blockId)
        var level = listOf(blockId)
        var height = 1
        while (height <= MAX) {
            val next = level.flatMap { graph.children[it].orEmpty() }.map { it.id }.filter { seen.add(it) }
            if (next.isEmpty()) break
            height++
            level = next
        }
        return height
    }

    /**
     * [blockId]를 [parentId] 아래에 둘 때 넘는가. 새 기록이면 [blockId]는 아직 없어 높이 1.
     */
    fun tooDeep(graph: ConnectionGraph, blockId: String, parentId: String?): Boolean =
        depthUnder(graph, parentId) + heightOf(graph, blockId) - 1 > MAX
}
