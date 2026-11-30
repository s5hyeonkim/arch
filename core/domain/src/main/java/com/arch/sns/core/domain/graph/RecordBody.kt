package com.arch.sns.core.domain.graph

/**
 * 기록 본문(2026-11-30). 기록마다 긴 글 하나, **글자와 줄바꿈만**(서식 없음). 저장 칸 `body`.
 * 요약([RecordSubtitle], 40자 한 줄)과 따로. 서버 `bodyValue`와 같은 규칙.
 */
object RecordBody {
    /** 저장·편집 상한(글자). */
    const val MAX = 5000
    /** 편집 칸에 남은 글자 수를 보이기 시작하는 때. */
    const val WARN_AT = 4500

    /** 줄바꿈을 \n으로, 빈 줄 셋 이상은 둘로, 앞뒤 공백 지움, [MAX]까지. 비면 null. */
    fun clean(raw: String?): String? {
        val t = raw.orEmpty()
            .replace("\r\n", "\n").replace('\r', '\n')
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
        if (t.isEmpty()) return null
        return if (t.codePointCount(0, t.length) <= MAX) t else t.substring(0, t.offsetByCodePoints(0, MAX))
    }

    /** 입력 중 한도(앞뒤 공백·빈 줄은 그대로 두고 길이만 자름). */
    fun limit(typed: String): String =
        if (typed.codePointCount(0, typed.length) <= MAX) typed else typed.substring(0, typed.offsetByCodePoints(0, MAX))

    /** 글자 수(코드 포인트). */
    fun length(s: String): Int = s.codePointCount(0, s.length)
}
