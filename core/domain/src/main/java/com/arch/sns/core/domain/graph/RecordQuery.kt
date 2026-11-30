package com.arch.sns.core.domain.graph

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 기록 찾기 말 읽기(2026-11-30). 입력줄 한 줄을 띄어쓰기로 나눠 낱말마다 본다.
 *
 * - 보통 낱말: **모두** 들어 있어야 한다(순서 상관없음). 타이틀·분류 > 요약·항목 값·링크 > 본문 순으로 점수.
 * - `@맛집`: 그 분류만(거르기). 여럿이면 그중 하나.
 * - 초성만(`ㄱㅈㅅㅈ`, 두 글자 이상): 타이틀 초성에 들어 있으면 맞음(글자로도 맞으면 맞음).
 * - 날짜(`11월`, `11월 3일`, `2026.11`, `2026.11.3`, `11.3`, `11/3`): 언제~기간이 그날·그달에 걸치면 맞음(글자로도 맞으면 맞음).
 */
object RecordQuery {
    sealed interface Token {
        /** 정규화한 낱말(띄어쓰기 없음, 소문자). */
        val n: String
        data class Word(override val n: String) : Token
        data class Keyword(override val n: String) : Token
        data class Initials(override val n: String) : Token
        data class Date(override val n: String, val year: Int?, val month: Int, val day: Int?) : Token
    }

    data class Parsed(val tokens: List<Token>) {
        val isEmpty: Boolean get() = tokens.isEmpty()
        val keywords: List<String> get() = tokens.filterIsInstance<Token.Keyword>().map { it.n }
        /** 글자로 찾는 낱말(분류 거르기 빼고). */
        val texts: List<Token> get() = tokens.filter { it !is Token.Keyword }
        /** 보통 낱말만 이어 붙인 것(타이틀 전체 일치 점수용). */
        val joined: String get() = tokens.filterIsInstance<Token.Word>().joinToString("") { it.n }
    }

    private const val CHO = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ"
    private val ymd = Regex("""^(\d{4})[.\-/](\d{1,2})(?:[.\-/](\d{1,2}))?\.?$""")
    private val md = Regex("""^(\d{1,2})[./](\d{1,2})\.?$""")
    private val mon = Regex("""^(\d{1,2})월(?:(\d{1,2})일)?$""")
    private val dayOnly = Regex("""^(\d{1,2})일$""")

    fun parse(q: String): Parsed {
        val raw = q.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val out = mutableListOf<Token>()
        for (w in raw) {
            val n = ConnectionGraph.normalize(w)
            if (n.isEmpty()) continue
            if (n.startsWith("@")) {
                val k = n.drop(1)
                if (k.isNotEmpty()) out += Token.Keyword(k)
                continue
            }
            // `11월 3일`: 앞 낱말이 날 없는 `N월`이면 날을 붙인다.
            val d1 = dayOnly.matchEntire(n)
            val prev = out.lastOrNull()
            if (d1 != null && prev is Token.Date && prev.day == null && prev.n.endsWith("월")) {
                val d = d1.groupValues[1].toInt()
                if (d in 1..31) { out[out.lastIndex] = prev.copy(n = prev.n + n, day = d); continue }
            }
            out += dateOf(n) ?: if (n.length >= 2 && n.all { it in CHO }) Token.Initials(n) else Token.Word(n)
        }
        return Parsed(out)
    }

    private fun dateOf(n: String): Token.Date? {
        ymd.matchEntire(n)?.let { m ->
            val y = m.groupValues[1].toInt(); val mo = m.groupValues[2].toInt(); val d = m.groupValues[3].toIntOrNull()
            if (mo in 1..12 && (d == null || d in 1..31)) return Token.Date(n, y, mo, d)
        }
        mon.matchEntire(n)?.let { m ->
            val mo = m.groupValues[1].toInt(); val d = m.groupValues[2].toIntOrNull()
            if (mo in 1..12 && (d == null || d in 1..31)) return Token.Date(n, null, mo, d)
        }
        md.matchEntire(n)?.let { m ->
            val mo = m.groupValues[1].toInt(); val d = m.groupValues[2].toInt()
            if (mo in 1..12 && d in 1..31) return Token.Date(n, null, mo, d)
        }
        return null
    }

    /** 한글 초성(그 밖 글자는 그대로, 띄어쓰기 뺌, 소문자). */
    fun initials(s: String): String = buildString {
        for (c in s) {
            when {
                c.isWhitespace() -> Unit
                c in '가'..'힣' -> append(CHO[(c - '가') / 588])
                else -> append(c.lowercaseChar())
            }
        }
    }

    /**
     * 묶음 점수. -1이면 안 맞음, 높을수록 위.
     * 타이틀 전체 일치(같음 3 · 앞부분 2 · 들어 있음 1)×10 + 낱말 중 가장 낮은 자리(타이틀·분류 같음 4, 앞부분 3, 들어 있음 2, 요약·항목·링크·날짜 1, 본문 0).
     */
    fun score(instances: List<GraphBlock>, latest: GraphBlock, q: Parsed, graph: ConnectionGraph?, zone: ZoneId): Int {
        if (q.isEmpty) return -1
        val kws = q.keywords
        if (kws.isNotEmpty() && ConnectionGraph.normalize(latest.keyword) !in kws) return -1
        val texts = q.texts
        if (texts.isEmpty()) return 0
        var low = Int.MAX_VALUE
        for (t in texts) {
            val tier = tier(t, instances, latest, graph, zone)
            if (tier < 0) return -1
            low = minOf(low, tier)
        }
        val j = q.joined
        val title = ConnectionGraph.normalize(latest.title)
        val whole = when {
            j.isEmpty() -> 0
            title == j -> 3
            title.startsWith(j) -> 2
            title.contains(j) -> 1
            else -> 0
        }
        return whole * 10 + low
    }

    private fun tier(t: Token, instances: List<GraphBlock>, latest: GraphBlock, graph: ConnectionGraph?, zone: ZoneId): Int {
        val text = textTier(t.n, instances, latest, graph)
        val special = when (t) {
            is Token.Initials -> if (initials(latest.title).contains(t.n)) 2 else -1
            is Token.Date -> if (instances.any { dateHit(it, t, zone) }) 1 else -1
            else -> -1
        }
        return maxOf(text, special)
    }

    /** 글자로: 타이틀·분류 4/3/2, 요약·항목 값·링크 1, 본문 0, 없음 -1. */
    fun textTier(n: String, instances: List<GraphBlock>, latest: GraphBlock, graph: ConnectionGraph?): Int {
        val title = ConnectionGraph.normalize(latest.title)
        val kw = ConnectionGraph.normalize(latest.keyword)
        return when {
            title == n || kw == n -> 4
            title.startsWith(n) || kw.startsWith(n) -> 3
            title.contains(n) || kw.contains(n) -> 2
            instances.any { b -> midHit(b, n, graph) } -> 1
            instances.any { b -> bodyHit(b, n) } -> 0
            else -> -1
        }
    }

    /** 요약·항목 값·링크(칸 이름·라벨·이어진 기록 타이틀). */
    internal fun midHit(b: GraphBlock, n: String, graph: ConnectionGraph?): Boolean =
        b.subtitle?.let { ConnectionGraph.normalize(it).contains(n) } == true ||
            b.fields.any { ConnectionGraph.normalize(it.text).contains(n) } ||
            RecordPath.linkHit(b, n, graph)

    internal fun bodyHit(b: GraphBlock, n: String): Boolean =
        b.body?.let { ConnectionGraph.normalize(it).contains(n) } == true

    private fun dateHit(b: GraphBlock, t: Token.Date, zone: ZoneId): Boolean {
        if (b.createdAt <= 0L) return false
        val s = Instant.ofEpochMilli(b.createdAt).atZone(zone).toLocalDate()
        val e = (b.endAt?.takeIf { it >= b.createdAt }?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }) ?: s
        val years = if (t.year != null) listOf(t.year) else (s.year..e.year).toList()
        for (y in years) {
            val from: LocalDate
            val to: LocalDate
            try {
                if (t.day != null) { from = LocalDate.of(y, t.month, t.day); to = from }
                else { from = LocalDate.of(y, t.month, 1); to = from.plusMonths(1).minusDays(1) }
            } catch (_: java.time.DateTimeException) { continue }
            if (!s.isAfter(to) && !e.isBefore(from)) return true
        }
        return false
    }

    /**
     * 찾은 칸 아래 한 줄(2026-11-30): 낱말이 타이틀·항목에는 없고 **요약이나 본문에만** 걸렸으면
     * 그 자리 앞뒤를 잘라 `…비가 와서 철학의 길을…`처럼. 아니면 null(항목 힌트를 쓴다).
     */
    fun snippet(b: GraphBlock, query: String, max: Int = 28): String? {
        val words = parse(query).texts.map { it.n }
        if (words.isEmpty()) return null
        val title = ConnectionGraph.normalize(b.title)
        val n = words.firstOrNull { w ->
            !title.contains(w) && b.fields.none { ConnectionGraph.normalize(it.text).contains(w) } &&
                (b.subtitle?.let { ConnectionGraph.normalize(it).contains(w) } == true || bodyHit(b, w))
        } ?: return null
        val src = listOfNotNull(b.subtitle, b.body).firstOrNull { ConnectionGraph.normalize(it).contains(n) } ?: return null
        val flat = src.replace(Regex("\\s+"), " ").trim()
        val at = indexIgnoringSpaces(flat, n)
        if (at < 0) return flat.take(max)
        val start = (at - max / 3).coerceAtLeast(0)
        val end = (start + max).coerceAtMost(flat.length)
        return (if (start > 0) "…" else "") + flat.substring(start, end).trim() + (if (end < flat.length) "…" else "")
    }

    /** 띄어쓰기를 무시하고 [n](정규화)이 시작하는 [s]의 자리. */
    private fun indexIgnoringSpaces(s: String, n: String): Int {
        val idx = mutableListOf<Int>()
        val sb = StringBuilder()
        s.forEachIndexed { i, c -> if (!c.isWhitespace()) { sb.append(c.lowercaseChar()); idx += i } }
        val k = sb.indexOf(n)
        return if (k < 0) -1 else idx[k]
    }
}
