package com.arch.sns.core.domain.grammar

import com.arch.sns.core.domain.model.CurrencyCode
import com.arch.sns.core.domain.model.FieldType

/**
 * 인라인 `#키:자료형 값` 줄의 보조.
 * 자료형 칸에서는 이름을 추천하고, 자료형이 정해지고 값이 비면 그 칸에 들어갈 값의 형식을 고른다.
 */
object InlineAssist {
    data class Hint(
        val types: List<String> = emptyList(),
        val valueExample: String? = null,
    )

    /** 값이 비어 있는 `#키:자료형` 줄에 얹는 형식 예시. 본문에는 넣지 않는다. */
    data class ValuePlaceholder(val at: Int, val text: String)

    /** 검색 추천에 올리는 자료형 이름. 점수·테이블은 자주 쓰는 크기만. */
    val types: List<String> = listOf(
        FieldType.Text.label,
        FieldType.Link.label,
        FieldType.Items.label,
        FieldType.Percent.label,
        FieldType.Number.label,
        FieldType.Place.label,
        FieldType.Date.label,
        FieldType.BlockRef.label,
        FieldType.Parent.label,
        FieldType.Score(5).label,
        FieldType.Score(10).label,
        FieldType.Currency(CurrencyCode.KRW).label,
        FieldType.Currency(CurrencyCode.JPY).label,
        FieldType.Currency(CurrencyCode.USD).label,
        FieldType.Currency(CurrencyCode.EUR).label,
        FieldType.Currency(CurrencyCode.CNY).label,
        FieldType.Table(2, 4).label,
        FieldType.Table(4, 2).label,
    )

    fun hint(body: String, cursor: Int): Hint {
        val slot = slot(body, cursor) ?: return Hint()
        // `#:`처럼 키가 비면 자료형을 추천하지 않는다. 화면은 "# 뒤에 키 이름을 글자로 적어 주세요"를 보인다.
        if (slot.typeStart >= 2 && body[slot.typeStart - 2] == '#') return Hint()
        val parsed = FieldType.parse(slot.typeText)
        val editingType = slot.cursor in slot.typeStart until slot.typeEnd
        if (parsed != null && !editingType && slot.valueText.isEmpty()) {
            return Hint(valueExample = valueExample(parsed))
        }
        if (slot.cursor in slot.typeStart..slot.typeEnd) {
            val query = if (slot.cursor >= slot.typeEnd) {
                slot.typeText
            } else {
                body.substring(slot.typeStart, slot.cursor)
            }
            return Hint(types = types.filter { it.startsWith(query, ignoreCase = true) })
        }
        return Hint()
    }

    /**
     * 커서가 있는 줄이 줄 머리부터 `@조각`(띄어쓰기 없음)이면 그 조각(`@` 뒤 글자, 빈 글자일 수 있음).
     * 키워드 후보와 "+ 새 기록 추가"를 보일 때 쓴다. 엔터나 띄어쓰기 없이 고르게 하려는 것.
     * `@1`처럼 글자로 시작하지 않아도 돌려준다. 화면이 "@ 뒤에는 글자가 와야 합니다"를 보이게.
     */
    fun atKeyword(body: String, cursor: Int): String? {
        val c = cursor.coerceIn(0, body.length)
        val lineStart = if (c == 0) 0 else body.lastIndexOf('\n', c - 1) + 1
        val newline = body.indexOf('\n', lineStart)
        val lineEnd = if (newline < 0) body.length else newline
        if (c != lineEnd) return null
        val line = body.substring(lineStart, lineEnd)
        if (!line.startsWith("@") || line.startsWith("\\@")) return null
        val fragment = line.substring(1)
        if (fragment.any { it.isWhitespace() || it == ':' }) return null
        return fragment
    }

    /** 값이 비어 있는 자료형 줄마다, 그 줄의 값 자리에 보여줄 예시. */
    fun valuePlaceholders(body: String): List<ValuePlaceholder> {
        if (body.isEmpty()) return emptyList()
        val result = mutableListOf<ValuePlaceholder>()
        var lineStart = 0
        while (lineStart <= body.length) {
            val newline = body.indexOf('\n', lineStart)
            val lineEnd = if (newline < 0) body.length else newline
            val line = body.substring(lineStart, lineEnd)
            val parsed = fieldLine(line)
            if (parsed != null) {
                val type = FieldType.parse(parsed.typeText)
                if (type != null && parsed.valueText.isEmpty()) {
                    val example = valueExample(type)
                    val at = parsed.valueStart
                    val ghost = if (at > 0 && !line[at - 1].isWhitespace()) " $example" else example
                    result += ValuePlaceholder(lineStart + at, ghost)
                } else if (type == FieldType.Items && unclosedList(parsed.valueText)) {
                    result += ValuePlaceholder(lineEnd, "]")
                }
            }
            if (newline < 0) break
            lineStart = newline + 1
        }
        return result
    }

    const val CLOSE_HINT = "엔터 두 번 치면 기록 종료"

    /**
     * 열린 블록 안에서 자료형 자리에 없는 이름을 쓴 줄들의 그 이름. 커서가 그 자료형을 치는 중이면 빼고 본다.
     * 화면이 빨간 경고를 보이고, 이 자료형이 있으면 블록은 닫히지 않는다(BlockRules의 UnknownType).
     */
    fun unknownTypes(body: String, cursor: Int): List<String> {
        if (body.isEmpty()) return emptyList()
        val lines = body.split('\n')
        val result = mutableListOf<String>()
        var lineStart = 0
        val open = Grammar.parse(body).filterIsInstance<Segment.Block>().filter { it.close == Close.Open }
        for ((index, line) in lines.withIndex()) {
            val inOpen = open.any { index > it.startLine && index < it.endLine }
            val parsed = if (inOpen) fieldLine(line) else null
            if (parsed != null && parsed.typeText.isNotEmpty() && FieldType.parse(parsed.typeText) == null) {
                val typing = cursor in (lineStart + parsed.typeStart)..(lineStart + parsed.typeEnd)
                if (!typing) result += parsed.typeText
            }
            lineStart += line.length + 1
        }
        return result
    }

    /**
     * 인라인 블록을 쓰는 중이면(본문 끝까지 열린 블록) 마지막 줄에 흐린 "엔터 두 번 치면 블록 종료".
     * 마지막 줄이 비어 있으면 그 줄에, 아니면 그 아래 줄에 보인다. 블록 뒤에 다른 글을 치는 중이면 보이지 않는다.
     */
    fun closeHint(body: String): ValuePlaceholder? {
        if (body.isEmpty()) return null
        val last = Grammar.parse(body).lastOrNull() as? Segment.Block ?: return null
        if (last.close != Close.Open) return null
        val lastLine = body.substring(body.lastIndexOf('\n') + 1)
        val text = if (lastLine.isBlank()) CLOSE_HINT else "\n$CLOSE_HINT"
        return ValuePlaceholder(body.length, text)
    }

    /**
     * 열린 블록 안에서 커서 줄이 `#`만 있거나 `#1`, `#:`처럼 `#` 바로 뒤가 글자가 아니면 true.
     * 화면이 "# 뒤에 키 이름을 글자로 적어 주세요"를 빨간 글씨로 보인다. 블록 밖의 `#`는 본문이라 보지 않는다.
     */
    fun needsKeyAfterHash(body: String, cursor: Int): Boolean {
        val c = cursor.coerceIn(0, body.length)
        val lineStart = if (c == 0) 0 else body.lastIndexOf('\n', c - 1) + 1
        val newline = body.indexOf('\n', lineStart)
        val lineEnd = if (newline < 0) body.length else newline
        val s = body.substring(lineStart, lineEnd).trimStart()
        if (s.isEmpty() || s[0] != '#') return false
        // 키는 숫자로 시작해도 되지만(`#2차`) 숫자만이면(`#1`) 안내한다(2026-11-09).
        val token = s.drop(1).takeWhile { !it.isWhitespace() && it != ':' }
        if (token.isNotEmpty() && token[0].isLetterOrDigit() && !token.all { it.isDigit() }) return false
        val lineIndex = body.substring(0, lineStart).count { it == '\n' }
        val block = Grammar.parse(body).filterIsInstance<Segment.Block>().lastOrNull { it.startLine < lineIndex }
            ?: return false
        return block.close == Close.Open
    }

    /**
     * 블록 안에서 `#키`까지만 친 줄(콜론·값 없음) 끝에 흐린 `:`을 보인다. 다음에 `:`과 자료형을 치라는 안내.
     * 블록 밖의 `#글자`(해시태그 같은 본문)에는 붙이지 않는다.
     */
    fun keyColonPlaceholders(body: String): List<ValuePlaceholder> {
        if (body.isEmpty()) return emptyList()
        val lines = body.split('\n')
        val starts = IntArray(lines.size)
        var offset = 0
        for (i in lines.indices) {
            starts[i] = offset
            offset += lines[i].length + 1
        }
        val result = mutableListOf<ValuePlaceholder>()
        for (block in Grammar.parse(body).filterIsInstance<Segment.Block>()) {
            for (i in (block.startLine + 1) until block.endLine.coerceAtMost(lines.size)) {
                val line = lines[i]
                val s = line.trimStart()
                if (s.length < 2 || s[0] != '#' || !Character.isLetterOrDigit(s.codePointAt(1))) continue
                if (s.drop(1).takeWhile { !it.isWhitespace() && it != ':' }.all { it.isDigit() }) continue
                if (s.any { it.isWhitespace() || it == ':' }) continue
                result += ValuePlaceholder(starts[i] + line.length, ":")
            }
        }
        return result
    }

    /** 추천을 고르면 자료형 칸을 그 이름으로 바꾸고 커서를 값 앞에 둔다. */
    fun applyType(body: String, cursor: Int, label: String): BracketAssist.Result? {
        val slot = slot(body, cursor) ?: return null
        var rest = body.substring(slot.typeEnd)
        rest = rest.dropWhile { it == ' ' || it == '\t' }
        val inserted = "$label "
        return BracketAssist.Result(
            text = body.substring(0, slot.typeStart) + inserted + rest,
            cursor = slot.typeStart + inserted.length,
        )
    }

    /**
     * 리스트는 열린 `[`가 있으면 `]`를 값 끝에 붙이고, 테이블은 `=` 뒤에 `()`를 연다.
     */
    fun assistEdit(before: String, after: String, cursor: Int): BracketAssist.Result? {
        stickListClose(after, cursor)?.let { return it }
        val slot = slot(after, cursor) ?: return null
        val type = FieldType.parse(slot.typeText) ?: return null
        val inserted = insertedChar(before, after) ?: return null
        if (type !is FieldType.Table || inserted != '=') return null
        return BracketAssist.onChanged(before, after, cursor)
    }

    /** 값 안의 `]`를 모두 끝으로 모아, 열린 `[`가 있는 동안 닫는 괄호가 마지막에 있게 한다. */
    private fun stickListClose(body: String, cursor: Int): BracketAssist.Result? {
        val c = cursor.coerceIn(0, body.length)
        val lineStart = if (c == 0) 0 else {
            val nl = body.lastIndexOf('\n', c - 1)
            if (nl < 0) 0 else nl + 1
        }
        val newline = body.indexOf('\n', lineStart)
        val lineEnd = if (newline < 0) body.length else newline
        val line = body.substring(lineStart, lineEnd)
        val parsed = fieldLine(line) ?: return null
        if (FieldType.parse(parsed.typeText) != FieldType.Items) return null
        val value = line.substring(parsed.valueStart)
        val stuck = stickListCloseValue(value) ?: return null
        val text = body.substring(0, lineStart) + line.substring(0, parsed.valueStart) + stuck + body.substring(lineEnd)
        val valueAt = lineStart + parsed.valueStart
        val rel = (c - valueAt).coerceIn(0, value.length)
        val removedBefore = value.take(rel).count { it == ']' }
        return BracketAssist.Result(text, (valueAt + rel - removedBefore).coerceIn(0, text.length))
    }

    private fun stickListCloseValue(value: String): String? {
        if (value.none { it == '[' }) return null
        val inner = value.filter { it != ']' }
        if (inner.none { it == '[' }) return inner.takeIf { it != value }
        val next = "$inner]"
        return next.takeIf { it != value }
    }

    private fun unclosedList(value: String): Boolean {
        val open = value.count { it == '[' }
        val close = value.count { it == ']' }
        return open > close
    }

    /** 값이 비어 있을 때 보여주는 형식. 예시일 뿐 본문에 넣지 않는다. */
    fun valueExample(type: FieldType): String = when (type) {
        FieldType.Text -> "한 줄의 문장"
        FieldType.Link -> "https://example.com"
        FieldType.Items -> "[항목, 항목]"
        FieldType.Percent -> "40%"
        FieldType.Number -> "3"
        is FieldType.Score -> if (type.max >= 5) "4.5" else type.max.toString()
        is FieldType.Currency -> if (type.code.minorDigits == 0) "18000" else "12.50"
        is FieldType.Table -> (0 until type.pairCount).joinToString(", ") { i ->
            "${('a' + i)}=(${i + 1})"
        }
        FieldType.Place -> "장소 이름을 치고 고르세요"
        FieldType.BlockRef, FieldType.Parent -> "@종류 타이틀을 치고 고르세요"
        FieldType.Date -> "2025/04/03~04/05"
    }

    private data class Slot(
        val typeStart: Int,
        val typeEnd: Int,
        val typeText: String,
        val valueText: String,
        val cursor: Int,
    )

    private data class FieldLine(
        val typeStart: Int,
        val typeEnd: Int,
        val typeText: String,
        val valueStart: Int,
        val valueText: String,
    )

    private fun slot(body: String, cursor: Int): Slot? {
        if (body.isEmpty()) return null
        val c = cursor.coerceIn(0, body.length)
        val lineStart = if (c == 0) 0 else {
            val nl = body.lastIndexOf('\n', c - 1)
            if (nl < 0) 0 else nl + 1
        }
        val newline = body.indexOf('\n', lineStart)
        val lineEnd = if (newline < 0) body.length else newline
        val line = body.substring(lineStart, lineEnd)
        val parsed = fieldLine(line) ?: return null
        return Slot(
            typeStart = lineStart + parsed.typeStart,
            typeEnd = lineStart + parsed.typeEnd,
            typeText = parsed.typeText,
            valueText = parsed.valueText,
            cursor = c,
        )
    }

    private fun fieldLine(line: String): FieldLine? {
        val hash = line.indexOf('#')
        if (hash < 0 || line.substring(0, hash).isNotBlank()) return null
        var i = hash + 1
        if (i >= line.length) return null
        val first = line[i]
        if (!first.isLetterOrDigit() && first != ':') return null
        if (line.substring(i).takeWhile { !it.isWhitespace() && it != ':' }.let { it.isNotEmpty() && it.all { c -> c.isDigit() } }) return null
        while (i < line.length && !line[i].isWhitespace() && line[i] != ':') i++
        if (i >= line.length || line[i] != ':') return null
        val typeStart = i + 1
        var typeEnd = typeStart
        var depth = 0
        while (typeEnd < line.length) {
            val ch = line[typeEnd]
            if (ch == '(') depth++
            if (ch == ')') depth--
            if (ch.isWhitespace() && depth <= 0) break
            typeEnd++
        }
        var valueStart = typeEnd
        while (valueStart < line.length && line[valueStart].isWhitespace()) valueStart++
        return FieldLine(
            typeStart = typeStart,
            typeEnd = typeEnd,
            typeText = line.substring(typeStart, typeEnd),
            valueStart = valueStart,
            valueText = line.substring(valueStart).trim(),
        )
    }

    private fun insertedChar(before: String, after: String): Char? {
        if (after.length != before.length + 1) return null
        val at = before.indices.firstOrNull { before[it] != after[it] } ?: before.length
        if (at > after.lastIndex || after.removeRange(at, at + 1) != before) return null
        return after[at]
    }
}
