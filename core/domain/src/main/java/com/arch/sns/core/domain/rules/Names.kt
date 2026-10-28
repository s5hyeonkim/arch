package com.arch.sns.core.domain.rules

import java.text.Normalizer
import java.util.Locale

/**
 * 키워드와 키 이름 규칙.
 * 저장 전에 정규화한다: 앞뒤 공백 제거, 유니코드 NFC, 영문 소문자.
 * 이름은 글자로 시작하고, 공백과 문법 기호를 쓸 수 없다.
 */
object Names {
    private val reserved = setOf('@', '#', ':', '/', '\\', '[', ']', '(', ')', '=', ',')

    fun normalize(raw: String): String =
        Normalizer.normalize(raw.trim(), Normalizer.Form.NFC).lowercase(Locale.ROOT)

    /** 문제가 없으면 null, 있으면 오류 코드. */
    fun check(raw: String): NameError? {
        val name = normalize(raw)
        return when {
            name.isEmpty() -> NameError.Empty
            name.codePointCount(0, name.length) > Limits.NAME -> NameError.TooLong
            !Character.isLetter(name.codePointAt(0)) -> NameError.BadStart
            name.any { it.isWhitespace() || it in reserved } -> NameError.BadChar
            else -> null
        }
    }
}

enum class NameError(val code: String) {
    Empty("empty"),
    TooLong("too_long"),
    BadStart("bad_start"),
    BadChar("bad_char"),
}
