package com.arch.sns.core.domain.graph

/**
 * 기록 요약(2026-11-16, 화면 말 2026-11-17). 타이틀 아래 짧은 정보 한 줄. 상태와 무관.
 * 저장 칸은 `subtitle`. 하위 줄에서는 더 짧게.
 */
object RecordSubtitle {
    /** 저장·편집 상한. */
    const val MAX = 40
    /** 하위 궤도에서 보이는 글자 수. */
    const val LIST_MAX = 8

    fun clean(raw: String?): String? {
        val t = raw?.trim().orEmpty().replace('\n', ' ')
        if (t.isEmpty()) return null
        return t.take(MAX)
    }

    /** 하위 줄용. 없으면 null. */
    fun listOf(block: GraphBlock): String? =
        clean(block.subtitle)?.let { if (it.length <= LIST_MAX) it else it.take(LIST_MAX) }
}
