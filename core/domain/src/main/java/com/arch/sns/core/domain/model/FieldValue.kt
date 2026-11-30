package com.arch.sns.core.domain.model

/** 칸의 값. 자료형마다 모양이 다르고, 비운 칸은 Empty다. */
sealed interface FieldValue {
    data object Empty : FieldValue
    data class Text(val value: String) : FieldValue
    data class Link(val href: String) : FieldValue
    data class Items(val items: List<String>) : FieldValue
    data class Percent(val value: Double) : FieldValue
    data class Number(val value: Double) : FieldValue
    data class Score(val value: Double) : FieldValue

    /** 최소 단위 정수. 18,000원 = 18000, $12.50 = 1250 */
    data class Money(val minor: Long) : FieldValue
    data class Pairs(val pairs: List<Pair<String, String>>) : FieldValue

    /** 기간(2026-11-11, 예전 날짜). [value]는 `YYYY/MM/DD`(하루) 또는 `YYYY/MM/DD~YYYY/MM/DD`. */
    data class Date(val value: String) : FieldValue

    /**
     * 장소. [kakaoId]가 있으면 카카오 장소 검색에서 고른 확인된 장소, 없으면 이름만 적은 확인 안 된 장소.
     * [area]는 동네(지번 주소의 시·구·동), [address]는 보이는 주소(도로명 우선).
     */
    data class Place(
        val name: String,
        val kakaoId: String? = null,
        val address: String? = null,
        val area: String? = null,
        val x: Double? = null,
        val y: Double? = null,
        val category: String? = null,
    ) : FieldValue {
        val verified: Boolean get() = kakaoId != null
        /** 카카오 장소, 또는 `g:` 구글 장소면 구글 지도(2026-11-22). */
        val url: String? get() = kakaoId?.let { com.arch.sns.core.domain.graph.MapLinks.place(it, name) }
    }

    /**
     * 다른 블록을 가리키는 값(2026-11-06). [label]은 칸에 보이는 글자(`@방문 글렌그란트 증류소`).
     * [blockId]가 있으면 후보에서 고른 확인된 블록, 없으면 글자만 적은 확인 안 된 블록.
     */
    data class BlockRef(
        val label: String,
        val blockId: String? = null,
        val keyword: String? = null,
        val title: String? = null,
        val ownerId: String? = null,
    ) : FieldValue {
        val verified: Boolean get() = blockId != null
    }
}

data class Field(
    val key: String,
    val type: FieldType,
    val value: FieldValue,
)
