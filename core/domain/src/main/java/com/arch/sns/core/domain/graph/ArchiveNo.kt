package com.arch.sns.core.domain.graph

/**
 * 아카이브 번호(2026-11-18, 안 A): **같은 기록은 같은 번호, 회차는 `-2`·`-3`**(만든 순서).
 *
 * 서버는 지금처럼 분류마다 발행할 때 번호를 하나씩 준다([GraphBlock.archiveNo]). 같은 기록은 저장하지 않고
 * 그릴 때 계산하므로([ConnectionGraph.sameRecords]) 번호도 그릴 때 계산한다:
 * 대상 번호 = 그 같은 기록 묶음(같은 주인)에서 가장 작은 서버 번호, 회차 = 서버 번호 순서로 몇 번째인가.
 * 언제를 고쳐도 회차 번호는 바뀌지 않는다. 회차로 쓰인 서버 번호는 대상 번호로 보이지 않아 대상 번호 사이가 빌 수 있다.
 */
object ArchiveNo {
    data class No(val base: Int, val sub: Int) {
        /** `004`, 회차면 `004-2`. */
        val text: String get() = "%03d".format(base) + if (sub > 1) "-$sub" else ""
    }

    private fun sameKeyword(a: GraphBlock, b: GraphBlock) =
        ConnectionGraph.normalize(a.keyword) == ConnectionGraph.normalize(b.keyword)

    /** 같은 기록 묶음 중 같은 주인이고 번호가 있는 것, 서버 번호 순. */
    private fun numbered(graph: ConnectionGraph, b: GraphBlock): List<GraphBlock> =
        graph.sameRecords(b).ifEmpty { listOf(b) }
            .filter { it.ownerId == b.ownerId && it.archiveNo != null }
            .sortedBy { it.archiveNo }

    fun of(graph: ConnectionGraph, b: GraphBlock): No? {
        val own = b.archiveNo ?: return null
        val list = numbered(graph, b)
        val base = list.firstOrNull()?.archiveNo ?: own
        val i = list.indexOfFirst { it.id == b.id }
        return No(base, if (i < 0) 1 else i + 1)
    }

    /** `ARCHIVE NO.004-2`. 번호가 없으면 null. */
    fun label(graph: ConnectionGraph, b: GraphBlock): String? = of(graph, b)?.let { "ARCHIVE NO.${it.text}" }

    data class Neighbor(val no: No, val block: GraphBlock)

    /**
     * 같은 분류·같은 주인의 이전·다음 **대상**(대상 번호 순). 각 대상은 가장 최근 회차.
     * 회차끼리는 넘기지 않는다(회차는 날짜 알약에서 고른다).
     */
    fun neighbors(graph: ConnectionGraph, b: GraphBlock): Pair<Neighbor?, Neighbor?> {
        val me = of(graph, b) ?: return null to null
        val groups = graph.blocks
            .filter { it.ownerId == b.ownerId && it.archiveNo != null && sameKeyword(it, b) }
            .groupBy { graph.repOf(it.id) }
            .mapNotNull { (rep, list) ->
                val latest = graph.byId[rep]?.takeIf { it.ownerId == b.ownerId } ?: list.maxBy { it.createdAt }
                list.minOf { it.archiveNo!! } to latest
            }
            .sortedBy { it.first }
        val i = groups.indexOfFirst { it.first == me.base }
        if (i < 0) return null to null
        fun at(j: Int) = groups.getOrNull(j)?.let { (base, blk) -> Neighbor(of(graph, blk) ?: No(base, 1), blk) }
        return at(i - 1) to at(i + 1)
    }
}
