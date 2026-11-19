package com.arch.sns.core.domain.graph

/** 언제(recordedAt) 허용 범위(2026-11-16). 하한 2000-01-01, 상한 지금+1년. */
object PlanWhen {
    const val MIN_MS: Long = 946_684_800_000L // Date.UTC(2000, 0, 1)
    const val MAX_AHEAD_MS: Long = 365L * 86_400_000L
    const val DAY_MS: Long = 86_400_000L

    fun ok(at: Long, now: Long = System.currentTimeMillis()): Boolean =
        at in MIN_MS..(now + MAX_AHEAD_MS)
}

/**
 * 계획 상태(2026-11-16). 선택값: 완료(기본)·예정·보류.
 * 하위 줄 요약([RecordSubtitle])과 무관. 예정·보류만 상태 글자 색(노랑·빨강).
 */
enum class PlanStatus {
    Planned,
    Held,
    Done,
    ;

    val wire: String
        get() = when (this) {
            Planned -> "planned"
            Held -> "held"
            Done -> "done"
        }

    /** 화면 글자. 완료는 비움. */
    val label: String
        get() = when (this) {
            Planned -> "예정"
            Held -> "보류"
            Done -> ""
        }

    companion object {
        fun parse(raw: String?): PlanStatus? = when (raw) {
            "planned" -> Planned
            "held" -> Held
            "done" -> Done
            else -> null
        }

        fun of(block: GraphBlock, now: Long = System.currentTimeMillis()): PlanStatus =
            block.planStatus ?: if (block.createdAt > now) Planned else Done

        /** 예정 → 완료 → 보류 → 예정(테스트·호환). 화면은 드롭으로 고른다(2026-11-17). */
        fun next(current: PlanStatus): PlanStatus = when (current) {
            Planned -> Done
            Done -> Held
            Held -> Planned
        }
    }
}
