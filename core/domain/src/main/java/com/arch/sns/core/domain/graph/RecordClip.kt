package com.arch.sns.core.domain.graph

/**
 * 기록 복사·붙여넣기용 클립(2026-11-24).
 * 분류·타이틀·항목·링크·사진·요약·상태·본문을 담고, 상위는 붙여넣을 때 정한다. 하위 기록은 포함하지 않는다.
 */
data class RecordClip(
    val keyword: String,
    val title: String,
    val fields: List<Map<String, Any?>>,
    val photos: List<String> = emptyList(),
    val subtitle: String? = null,
    val planStatus: PlanStatus? = null,
    /** 본문(2026-11-30). */
    val body: String? = null,
    /** 원래 기록 시각(하위를 함께 붙일 때 하위는 이 때를 지킨다, 2026-12-07). */
    val recordedAt: Long = 0L,
    /** 하위 기록(2026-12-07, 폴더 복사): 원래 아래에 있던 기록 모두(회차 포함), 오래된 것부터. */
    val children: List<RecordClip> = emptyList(),
) {
    /** 하위 기록 수(모든 단계). */
    val descendantCount: Int get() = children.sumOf { 1 + it.descendantCount }

    /** 자기부터 가장 깊은 하위까지 단계 수(자기만이면 1). */
    val height: Int get() = 1 + (children.maxOfOrNull { it.height } ?: 0)

    companion object {
        /** [graph]가 있으면 하위까지(최대 [GraphDepth.MAX] 단계). */
        fun of(b: GraphBlock, graph: ConnectionGraph? = null): RecordClip = tree(b, graph, GraphDepth.MAX, hashSetOf(b.id))

        private fun tree(b: GraphBlock, graph: ConnectionGraph?, left: Int, seen: MutableSet<String>): RecordClip =
            one(b).copy(
                children = if (graph == null || left <= 1) emptyList()
                else graph.children[b.id].orEmpty().filter { seen.add(it.id) }.sortedBy { it.createdAt }
                    .map { tree(it, graph, left - 1, seen) },
            )

        private fun one(b: GraphBlock): RecordClip = RecordClip(
            keyword = b.keyword,
            title = b.title,
            fields = b.wire
                .filter { GraphWire.kindOf(it) != "parent" }
                .map(::copyWire),
            photos = b.photos.take(GraphWire.MAX_PHOTOS),
            subtitle = RecordSubtitle.clean(b.subtitle),
            planStatus = b.planStatus,
            body = RecordBody.clean(b.body),
            recordedAt = b.createdAt,
        )

        /** wire 칸을 붙여넣기용으로 얕게 복제(중첩 map·list). */
        private fun copyWire(field: Map<String, Any?>): Map<String, Any?> =
            field.mapValues { (_, v) -> copyValue(v) }

        private fun copyValue(v: Any?): Any? = when (v) {
            is Map<*, *> -> v.entries.mapNotNull { (k, x) ->
                (k as? String)?.let { it to copyValue(x) }
            }.toMap()
            is List<*> -> v.map { copyValue(it) }
            else -> v
        }
    }
}
