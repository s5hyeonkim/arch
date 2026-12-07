package com.arch.sns.core.domain.graph

import java.text.Collator
import java.util.Locale

/**
 * 궤도 정렬(2026-12-07): 모두 함께 보이되 순서만 바꾼다. 기본은 직접 정렬(끌어 놓은 순서).
 * 분류순 = 많은 분류부터 묶고(분류는 확장자), 묶음 안은 직접 정렬. 이름순 = 타이틀 가나다. 최근 변경순 = 고친 때가 늦은 것부터.
 * 같은 정렬을 다시 고르면 거꾸로([order]의 reverse). [descending]은 기본 방향이 내림인지(표시 ↑↓에 씀).
 */
enum class OrbitSort(val label: String, val descending: Boolean) {
    Manual("직접 정렬", false),
    Kind("분류순", true),
    Name("이름순", false),
    Recent("최근 변경순", true);

    /** 표시 화살표: 오름 ↑, 내림 ↓. 거꾸로면 뒤집힘. */
    fun arrow(reverse: Boolean): String = if (descending != reverse) "↓" else "↑"

    /** 보일 순서의 원래 자리 번호. [reverse]면 거꾸로. */
    fun order(items: List<RecordPath.Group>, reverse: Boolean = false): List<Int> {
        val base = when (this) {
            Manual -> items.indices.toList()
            Kind -> {
                val rank = KindChips.of(items).mapIndexed { i, c -> c.keyword to i }.toMap()
                items.indices.sortedWith(compareBy<Int> { rank[items[it].latest.keyword] ?: Int.MAX_VALUE }.thenBy { it })
            }
            Name -> {
                val c = Collator.getInstance(Locale.KOREAN)
                items.indices.sortedWith { a, b -> c.compare(items[a].latest.title, items[b].latest.title).takeIf { it != 0 } ?: a.compareTo(b) }
            }
            Recent -> items.indices.sortedWith(compareByDescending<Int> { items[it].touchedAt }.thenBy { it })
        }
        return if (reverse) base.reversed() else base
    }
}
