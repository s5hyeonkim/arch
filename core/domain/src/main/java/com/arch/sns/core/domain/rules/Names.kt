package com.arch.sns.core.domain.rules

import java.text.Normalizer
import java.util.Locale

/**
 * 키워드와 키 이름 규칙.
 * 저장 전에 정규화한다: 앞뒤 공백 제거, 유니코드 NFC, 영문 소문자.
 * 공백과 문법 기호를 쓸 수 없다. 종류(키워드)는 숫자로 시작하거나 숫자만이어도 된다(2026-11-11, `@2025`).
 */
object Names {
    private val reserved = setOf('@', '#', ':', '/', '\\', '[', ']', '(', ')', '=', ',')

    /** 키 이름에는 괄호를 쓸 수 있다(`#가격(원)`, 2026-11-11). 키는 띄어쓰기나 `:`에서 끝나서 문법과 부딪히지 않는다. */
    private val reservedInKey = reserved - setOf('(', ')')

    fun normalize(raw: String): String =
        Normalizer.normalize(raw.trim(), Normalizer.Form.NFC).lowercase(Locale.ROOT)

    /**
     * 키 이름 규칙(2026-11-09): 키워드와 같되 숫자로 시작해도 된다(`#2차`). 숫자만으로는 쓸 수 없다(`#2024`).
     */
    fun checkKey(raw: String): NameError? {
        val name = normalize(raw)
        return when {
            name.isEmpty() -> NameError.Empty
            name.codePointCount(0, name.length) > Limits.NAME -> NameError.TooLong
            name.any { it.isWhitespace() || it in reservedInKey } -> NameError.BadChar
            name.all { it.isDigit() } -> NameError.OnlyDigits
            else -> null
        }
    }

    /** 키워드(종류) 이름 규칙. 숫자로 시작하거나 숫자만이어도 된다(2026-11-11). 문제가 없으면 null, 있으면 오류 코드. */
    fun check(raw: String): NameError? {
        val name = normalize(raw)
        return when {
            name.isEmpty() -> NameError.Empty
            name.codePointCount(0, name.length) > Limits.NAME -> NameError.TooLong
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
    /** 키 이름이 숫자로만 됨(키만, 2026-11-09). */
    OnlyDigits("only_digits"),
}
