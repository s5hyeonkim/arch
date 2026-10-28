package com.arch.sns.core.domain.model

/** 칸의 값. 자료형마다 모양이 다르고, 비운 칸은 Empty다. */
sealed interface FieldValue {
    data object Empty : FieldValue
    data class Text(val value: String) : FieldValue
    data class Items(val items: List<String>) : FieldValue
    data class Percent(val value: Double) : FieldValue
    data class Number(val value: Double) : FieldValue
    data class Score(val value: Double) : FieldValue

    /** 최소 단위 정수. 18,000원 = 18000, $12.50 = 1250 */
    data class Money(val minor: Long) : FieldValue
    data class Pairs(val pairs: List<Pair<String, String>>) : FieldValue
}

data class Field(
    val key: String,
    val type: FieldType,
    val value: FieldValue,
)
