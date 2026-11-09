package com.arch.sns.core.domain.grammar

/**
 * 리스트·테이블 값 자리의 자동 괄호.
 * - `[` → `[]`, 커서 안쪽
 * - `=` → `=()`, 커서 안쪽
 * - 빈 리스트 칸 포커스 → `[]`
 */
object BracketAssist {
    data class Result(val text: String, val cursor: Int)

    fun seedList(value: String): Result? {
        if (value.isNotBlank()) return null
        return Result("[]", 1)
    }

    /**
     * @param before 편집 전 텍스트
     * @param after 편집 직후 텍스트(플랫폼이 준 값)
     * @param cursor after 기준 커서
     */
    fun onChanged(before: String, after: String, cursor: Int): Result? {
        if (cursor <= 0) return null
        val delta = after.length - before.length
        if (delta != 1) return null
        val ch = after[cursor - 1]
        return when (ch) {
            '[' -> wrap(after, cursor, ']')
            '=' -> wrap(after, cursor, ')')
            else -> null
        }
    }

    private fun wrap(after: String, cursor: Int, close: Char): Result? {
        // `[` → `[]`, `=` → `=()`
        if (close == ']') {
            val text = after.substring(0, cursor) + "]" + after.substring(cursor)
            return Result(text, cursor)
        }
        // `=` 직후에 `()`
        val text = after.substring(0, cursor) + "()" + after.substring(cursor)
        return Result(text, cursor + 1)
    }
}
