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
) {
    companion object {
        fun of(b: GraphBlock): RecordClip = RecordClip(
            keyword = b.keyword,
            title = b.title,
            fields = b.wire
                .filter { GraphWire.kindOf(it) != "parent" }
                .map(::copyWire),
            photos = b.photos.take(GraphWire.MAX_PHOTOS),
            subtitle = RecordSubtitle.clean(b.subtitle),
            planStatus = b.planStatus,
            body = RecordBody.clean(b.body),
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
