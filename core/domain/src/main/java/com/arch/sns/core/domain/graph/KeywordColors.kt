package com.arch.sns.core.domain.graph

/**
 * 종류(키워드) 색(2026-11-10). 새 종류를 만들 때 사용자가 10색 중 하나를 고르고, 연결 화면과 새 기록 화면이 그 색을 쓴다.
 * 고른 적 없는 종류(예전 기록, 샘플)는 이름으로 정한 색(예전 규칙)을 그대로 쓴다.
 * 색은 차례 번호(0~9)로 저장한다. 실제 색은 화면(연결 화면 팔레트)이 정한다.
 */
object KeywordColors {
    const val SIZE = 10

    /** 차례 번호의 이름(접근성 설명용). */
    val NAMES = listOf("하늘", "분홍", "노랑", "살구", "세이지", "연보라", "청록", "페리윙클", "연두", "모래")

    /** 고른 색이 없을 때: 이름으로 정한 색(예전 규칙과 같다). */
    fun hashIndex(keyword: String): Int = (keyword.hashCode() and 0x7fffffff) % SIZE

    fun indexOf(keyword: String, assigned: Map<String, Int>): Int =
        assigned[keyword]?.takeIf { it in 0 until SIZE } ?: hashIndex(keyword)

    /** 새 종류의 처음 색: 내 종류들이 가장 적게 쓰는 색(같으면 앞 차례). 겹침을 줄인다. */
    fun suggest(keywords: Collection<String>, assigned: Map<String, Int>): Int {
        val used = IntArray(SIZE)
        keywords.filter { it.isNotBlank() }.distinct().forEach { used[indexOf(it, assigned)]++ }
        return (0 until SIZE).minByOrNull { used[it] } ?: 0
    }
}
