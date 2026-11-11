package com.arch.sns.core.domain.grammar

import com.arch.sns.core.domain.model.TemplateField
import com.arch.sns.core.domain.rules.RawField

/**
 * 본문 안의 인라인 문법을 읽는다. 명세의 "문법"과 "블록을 닫을 때".
 *
 * - 열린 블록이 없을 때 `@키워드 타이틀` 줄이 블록을 연다. 이어지는 `#키:자료형 값`(또는 `#키 값`) 줄이 그 블록의 칸이다.
 * - 줄 규칙은 엔터를 친 줄에만 적용한다. 마지막 `\n` 뒤의 줄은 아직 쓰는 중이라 닫지도, 링크하지도 않는다.
 * - 블록은 빈 줄 두 번(칸 줄 끝에서 엔터 두 번)이나 `#`·`@`로 시작하지 않는 문장 줄에서 닫힌다. 문장 줄은 본문으로 남는다.
 * - 블록이 열려 있는 동안의 `@키워드 타이틀` 줄은 블록을 닫지 않고 링크가 된다([Segment.Block.links]).
 * - 발행으로 닫는 것은 문법이 아니라 작성 상태가 맡는다.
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
                is AtLine -> {
                    flushText()
                    val start = i
                    val fields = mutableListOf<RawField>()
                    val links = mutableListOf<Segment.Link>()
                    var blanks = 0
                    var close: Close = Close.Open
                    var end = lines.size
                    var typingTail = false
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
                        if (i == lines.lastIndex) {
                            // 아직 엔터를 치지 않은 줄. 블록은 열린 채로 두고, 그 줄(과 앞의 빈 줄)은 블록 밖에 둔다.
                            // 엔터를 치면 문장 줄은 닫기, @ 줄은 링크로 판단한다.
                            end = i - blanks
                            i -= blanks
                            typingTail = true
                            break
                        }
                        val link = atLine(line)
                        if (link != null) {
                            // 열린 블록 안의 @ 줄은 링크. 블록은 닫지 않는다.
                            blanks = 0
                            links += Segment.Link(link.keyword, link.title, line = i)
                            i++
                            continue
                        }
                        // 블록 끝. 빈 줄 하나가 앞에 있었다면 그 빈 줄은 본문 쪽으로 돌려준다.
                        close = Close.PlainLine
                        end = i - blanks
                        i -= blanks
                        break
                    }
                    if (close == Close.Open && i >= lines.size) {
                        // 끝까지 닫히지 않았다. 끝에 붙은 빈 줄 하나는 블록에 넣지 않는다.
                        end = lines.size - blanks
                    }
                    segments += Segment.Block(head.keyword, head.title, fields, links, close, startLine = start, endLine = end)
                    if (typingTail) {
                        // 쓰는 중인 줄은 새 블록을 열지 않는다. 남은 줄은 그대로 본문.
                        while (i < lines.size) text += lines[i++]
                    }
                    // 그 밖에는 i가 다음에 읽을 줄(블록 밖)을 가리킨다.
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
        fields.map { "#${it.key}:${it.type.label} " + it.startRaw }

    /** 테이블 값 `크기=(32cm), 무게=()`의 키들. 모양이 틀린 조각은 건너뛴다. */
    fun tableKeysOf(raw: String): List<String> =
        Regex("""([^,=()\s][^,=()]*?)\s*=\s*\(""").findAll(raw).map { it.groupValues[1].trim() }
            .filter { it.isNotEmpty() }.distinct().toList()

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

    /**
     * 보여 줄 본문. 작성 때의 `#키:자료형 값`에서 자료형을 빼고 키와 값만 남긴다.
     */
    fun display(body: String): String =
        body.split('\n').joinToString("\n") { line ->
            val field = fieldLine(line)
            if (field == null) unescape(line)
            else buildString {
                append('#').append(field.key)
                if (field.raw.isNotEmpty()) append(' ').append(field.raw)
            }
        }

    /** 본문을 보여 줄 때 `\@`, `\#`의 역슬래시를 뗀다. */
    fun unescape(text: String): String = text.replace("\\@", "@").replace("\\#", "#")

    // ---------- 줄 읽기 ----------

    /** `@키워드 타이틀` 줄. 열린 블록이 없으면 블록을 열고, 있으면 링크가 된다. */
    private data class AtLine(val keyword: String, val title: String)

    private fun atLine(line: String): AtLine? {
        val s = line.trim()
        if (s.length < 2 || s[0] != '@' || !Character.isLetterOrDigit(s.codePointAt(1))) return null
        var end = 1
        while (end < s.length && !s[end].isWhitespace() && s[end] != ':') end++
        val keyword = s.substring(1, end)
        val rest = s.substring(end)
        if (rest.startsWith(":")) return null
        return AtLine(keyword, rest.trim())
    }

    /**
     * `#키:자료형 값` 또는 `#키 값`. `#:자료형 값`처럼 키가 비면 키 없는 칸(나중에 버려짐).
     * `#` 바로 뒤가 글자도 `:`도 아니면 칸이 아니다.
     */
    private fun fieldLine(line: String): RawField? {
        val s = line.trim()
        if (s.length < 2 || s[0] != '#') return null
        val first = s.codePointAt(1)
        // 키는 숫자로 시작해도 된다(`#2차`, 2026-11-09). 숫자만인 키는 블록 규칙이 막는다.
        if (!Character.isLetterOrDigit(first) && s[1] != ':') return null
        var end = 1
        while (end < s.length && !s[end].isWhitespace() && s[end] != ':') end++
        val key = s.substring(1, end)
        // 숫자만인 `#1 순위`는 칸이 아니라 문장이다(키는 숫자만으로 쓸 수 없음).
        if (key.isNotEmpty() && key.all { it.isDigit() }) return null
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
        /** 이 블록이 열려 있는 동안 엔터를 친 `@` 줄. 줄 번호는 블록 범위 안에 있다. */
        val links: List<Link>,
        val close: Close,
        val startLine: Int,
        val endLine: Int,
    ) : Segment

    /** 열린 블록 안의 링크 줄. 최상위 조각이 아니라 [Block.links]에만 들어간다. */
    data class Link(val keyword: String, val title: String, val line: Int)
}

/** 블록이 무엇으로 닫혔는가. Open은 아직 작성 중. 발행으로 닫는 것은 여기에 없다. */
enum class Close { BlankLines, PlainLine, Open }
