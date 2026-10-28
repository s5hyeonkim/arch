package com.arch.sns.core.domain.grammar

import com.arch.sns.core.domain.model.TemplateField
import com.arch.sns.core.domain.rules.RawField

/**
 * 본문 안의 인라인 문법을 읽는다. 명세의 "문법"과 "블록을 닫을 때".
 *
 * - `@키워드 타이틀` 줄이 블록을 연다. 이어지는 `#키:자료형 값`(또는 `#키 값`) 줄이 그 블록의 칸이다.
 * - 블록은 빈 줄 두 번, 새 `@` 줄, `#`으로 시작하지 않는 일반 문장 줄에서 닫힌다. 일반 문장 줄은 본문으로 남는다.
 * - `@키워드:링크 타이틀` 줄은 기존 블록을 이 글에 링크한다. 블록 안에 머물지 않는다.
 * - `@`나 `#` 바로 뒤가 글자가 아니면 문법이 아니다. `\@`, `\#`는 글자 그대로다.
 * - 닫히지 않은 채 본문 끝까지 간 블록은 열린 블록이다(작성 중).
 */
object Grammar {

    fun parse(body: String): List<Segment> {
        val lines = body.split('\n')
        val segments = mutableListOf<Segment>()
        val text = mutableListOf<String>()
        fun flushText() {
            if (text.isNotEmpty()) {
                segments += Segment.Text(text.joinToString("\n"))
                text.clear()
            }
        }

        var i = 0
        while (i < lines.size) {
            when (val head = atLine(lines[i])) {
                is AtLine.Link -> {
                    flushText()
                    segments += Segment.Link(head.keyword, head.title, line = i)
                    i++
                }
                is AtLine.Open -> {
                    flushText()
                    val start = i
                    val fields = mutableListOf<RawField>()
                    var blanks = 0
                    var close: Close = Close.Open
                    var end = lines.size
                    i++
                    while (i < lines.size) {
                        val line = lines[i]
                        if (line.isBlank()) {
                            blanks++
                            if (blanks >= 2) {
                                close = Close.BlankLines
                                end = i + 1
                                i++
                                break
                            }
                            i++
                            continue
                        }
                        val field = fieldLine(line)
                        if (field != null) {
                            blanks = 0
                            fields += field
                            i++
                            continue
                        }
                        // 블록 끝. 빈 줄 하나가 앞에 있었다면 그 빈 줄은 본문 쪽으로 돌려준다.
                        close = if (atLine(line) != null) Close.NextAt else Close.PlainLine
                        end = i - blanks
                        i -= blanks
                        break
                    }
                    if (close == Close.Open) {
                        // 끝까지 닫히지 않았다. 끝에 붙은 빈 줄 하나는 블록에 넣지 않는다.
                        end = lines.size - blanks
                    }
                    segments += Segment.Block(head.keyword, head.title, fields, close, startLine = start, endLine = end)
                    // Open/NextAt/PlainLine이면 i가 다음에 읽을 줄을 가리킨다.
                    if (close == Close.Open) i = lines.size
                }
                null -> {
                    text += lines[i]
                    i++
                }
            }
        }
        flushText()
        return segments
    }

    /** 양식을 부를 때 `@키워드 타이틀` 줄 아래에 넣을 줄들. 값 자리는 비운다. */
    fun templateLines(fields: List<TemplateField>): List<String> =
        fields.map { "#${it.key}:${it.type.label} " }

    /** 블록을 다시 문법 문장으로 펼친다. 값은 Values.format으로 만든 글자. */
    fun render(keyword: String, title: String, fields: List<RawField>): String = buildString {
        append('@').append(keyword)
        if (title.isNotBlank()) append(' ').append(title.trim())
        for (field in fields) {
            append('\n').append('#').append(field.key)
            field.typeLabel?.let { append(':').append(it) }
            if (field.raw.isNotEmpty()) append(' ').append(field.raw)
        }
    }

    /** 본문을 보여 줄 때 `\@`, `\#`의 역슬래시를 뗀다. */
    fun unescape(text: String): String = text.replace("\\@", "@").replace("\\#", "#")

    // ---------- 줄 읽기 ----------

    private sealed interface AtLine {
        data class Open(val keyword: String, val title: String) : AtLine
        data class Link(val keyword: String, val title: String) : AtLine
    }

    private fun atLine(line: String): AtLine? {
        val s = line.trim()
        if (s.length < 2 || s[0] != '@' || !Character.isLetter(s.codePointAt(1))) return null
        var end = 1
        while (end < s.length && !s[end].isWhitespace() && s[end] != ':') end++
        val keyword = s.substring(1, end)
        val rest = s.substring(end)
        return when {
            rest.startsWith(":링크") && (rest.length == 3 || rest[3].isWhitespace()) ->
                AtLine.Link(keyword, rest.substring(3).trim())
            rest.startsWith(":") -> null
            else -> AtLine.Open(keyword, rest.trim())
        }
    }

    /**
     * `#키:자료형 값` 또는 `#키 값`. `#:자료형 값`처럼 키가 비면 키 없는 칸(나중에 버려짐).
     * `#` 바로 뒤가 글자도 `:`도 아니면 칸이 아니다.
     */
    private fun fieldLine(line: String): RawField? {
        val s = line.trim()
        if (s.length < 2 || s[0] != '#') return null
        val first = s.codePointAt(1)
        if (!Character.isLetter(first) && s[1] != ':') return null
        var end = 1
        while (end < s.length && !s[end].isWhitespace() && s[end] != ':') end++
        val key = s.substring(1, end)
        if (end < s.length && s[end] == ':') {
            var typeEnd = end + 1
            var depth = 0
            while (typeEnd < s.length) {
                val c = s[typeEnd]
                if (c == '(') depth++
                if (c == ')') depth--
                if (c.isWhitespace() && depth <= 0) break
                typeEnd++
            }
            val type = s.substring(end + 1, typeEnd)
            return RawField(key, type.ifEmpty { null }, s.substring(typeEnd).trim())
        }
        return RawField(key, null, s.substring(end).trim())
    }
}

/** 본문을 읽은 결과의 한 조각. 줄 번호는 0부터, endLine은 포함하지 않는다. */
sealed interface Segment {
    data class Text(val text: String) : Segment

    data class Block(
        val keyword: String,
        val title: String,
        val fields: List<RawField>,
        val close: Close,
        val startLine: Int,
        val endLine: Int,
    ) : Segment

    data class Link(val keyword: String, val title: String, val line: Int) : Segment
}

/** 블록이 무엇으로 닫혔는가. Open은 아직 작성 중. */
enum class Close { BlankLines, NextAt, PlainLine, Open }
