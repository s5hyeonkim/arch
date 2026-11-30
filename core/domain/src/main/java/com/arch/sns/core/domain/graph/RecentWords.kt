package com.arch.sns.core.domain.graph

/** 기록 찾기 최근 검색어(2026-11-30). 이 기기에만, 최근 것 먼저, 같은 말(띄어쓰기·대소문자 무시)은 하나, [MAX]개까지. */
object RecentWords {
    const val MAX = 6

    fun add(list: List<String>, word: String): List<String> {
        val w = word.trim().replace(Regex("\\s+"), " ")
        if (w.isEmpty()) return list
        val n = ConnectionGraph.normalize(w)
        return (listOf(w) + list.filterNot { ConnectionGraph.normalize(it) == n }).take(MAX)
    }

    fun read(s: String?): List<String> = s.orEmpty().split('\n').map { it.trim() }.filter { it.isNotEmpty() }.take(MAX)

    fun write(list: List<String>): String = list.joinToString("\n")
}
