package com.arch.sns.core.domain.rules

import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.domain.model.FieldValue
import java.math.BigDecimal

/**
 * 칸에 적힌 글자를 자료형에 맞는 값으로 바꾼다.
 * 인라인 문법과 블록 모드 칸이 같은 함수를 쓴다. 빈 글자는 Empty(값만 비운 칸)다.
 */
object Values {

    fun parse(type: FieldType, raw: String): ValueResult {
        val text = raw.trim()
        if (text.isEmpty()) return ValueResult.Ok(FieldValue.Empty)
        return when (type) {
            FieldType.Text -> text(text)
            FieldType.Link -> url(text)
            FieldType.Items -> items(text)
            FieldType.Percent -> percent(text)
            FieldType.Number -> decimal(text)?.let { ValueResult.Ok(FieldValue.Number(it.toDouble())) }
                ?: fail(ValueError.NotANumber)
            is FieldType.Score -> score(type, text)
            is FieldType.Currency -> money(type, text)
            is FieldType.Table -> pairs(type, text)
            // 본문에는 이름만. 고른 장소의 주소·좌표는 작성 상태(ComposerState.places)가 따로 붙인다.
            FieldType.Place -> if ('\n' in text) fail(ValueError.Multiline) else ValueResult.Ok(FieldValue.Place(text))
            // 본문에는 `@키워드 타이틀` 글자만. 고른 블록의 id는 작성 상태(ComposerState.blockRefs)가 따로 붙인다.
            FieldType.BlockRef, FieldType.Parent ->
                if ('\n' in text) fail(ValueError.Multiline) else ValueResult.Ok(FieldValue.BlockRef(text))
            FieldType.Date -> date(text)?.let { ValueResult.Ok(FieldValue.Date(it)) } ?: fail(ValueError.NotADate)
        }
    }

    /** parse의 반대. 값을 사람이 칸에 적는 글자로 되돌린다. parse(format(v)) == v */
    fun format(type: FieldType, value: FieldValue): String = when (value) {
        FieldValue.Empty -> ""
        is FieldValue.Text -> value.value
        is FieldValue.Link -> value.href
        is FieldValue.Items -> "[${value.items.joinToString(", ")}]"
        is FieldValue.Percent -> plain(value.value) + "%"
        is FieldValue.Number -> plain(value.value)
        is FieldValue.Score -> plain(value.value)
        is FieldValue.Money -> {
            val digits = (type as? FieldType.Currency)?.code?.minorDigits ?: 0
            BigDecimal.valueOf(value.minor, digits).toPlainString()
        }
        is FieldValue.Pairs -> value.pairs.joinToString(", ") { (k, v) -> "$k=($v)" }
        is FieldValue.Place -> value.name
        is FieldValue.BlockRef -> value.label
        is FieldValue.Date -> value.value
    }

    private val dateParts = Regex("""^(\d{4})[.\-/ ]\s*(\d{1,2})[.\-/ ]\s*(\d{1,2})\.?$""")
    private val dateCompact = Regex("""^(\d{4})(\d{2})(\d{2})$""")

    /**
     * 날짜를 치는 동안 `/`를 넣는다(2026-11-10). 숫자만 쳐도 `2025` → `2025/`, `202504` → `2025/04/`, `20250403` → `2025/04/03`.
     * `.`·`-`은 `/`로 바꾼다. [adding]이 false(지우는 중)면 끝에 `/`를 붙이지 않아 지울 수 있다.
     */
    fun typingDate(raw: String, adding: Boolean): String {
        val limits = intArrayOf(4, 2, 2)
        val out = StringBuilder()
        var seg = 0
        var len = 0
        for (ch in raw) {
            val c = if (ch == '.' || ch == '-') '/' else ch
            if (c == '/') {
                if (len > 0 && seg < 2) { out.append('/'); seg++; len = 0 }
                continue
            }
            if (!c.isDigit()) continue
            if (len == limits[seg]) {
                if (seg == 2) continue
                out.append('/'); seg++; len = 0
            }
            out.append(c); len++
        }
        if (adding && seg < 2 && len == limits[seg] && !raw.endsWith("/") ) out.append('/')
        return out.toString()
    }

    /** `2025.4.3`, `2025-04-03`, `2025/4/3`, `20250403` → `2025/04/03`. 없는 날짜면 null(2026-11-10). */
    fun date(text: String): String? {
        val m = dateParts.matchEntire(text.trim()) ?: dateCompact.matchEntire(text.trim()) ?: return null
        val (y, mo, d) = m.destructured
        val day = runCatching { java.time.LocalDate.of(y.toInt(), mo.toInt(), d.toInt()) }.getOrNull() ?: return null
        return "%04d/%02d/%02d".format(day.year, day.monthValue, day.dayOfMonth)
    }

    private fun plain(number: Double): String = BigDecimal.valueOf(number).stripTrailingZeros().toPlainString()

    private fun text(text: String): ValueResult =
        if ('\n' in text) fail(ValueError.Multiline) else ValueResult.Ok(FieldValue.Text(text))

    /** http(s) 주소. 스킴이 없으면 https:// 를 붙인다. */
    private fun url(text: String): ValueResult {
        if ('\n' in text) return fail(ValueError.Multiline)
        if (text.any { it.isWhitespace() }) return fail(ValueError.NotAUrl)
        val href = if ("://" in text) text else "https://$text"
        val uri = runCatching { java.net.URI(href) }.getOrNull() ?: return fail(ValueError.NotAUrl)
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return fail(ValueError.NotAUrl)
        val host = uri.host ?: return fail(ValueError.NotAUrl)
        if ('.' !in host) return fail(ValueError.NotAUrl)
        return ValueResult.Ok(FieldValue.Link(href))
    }

    private fun percent(text: String): ValueResult {
        val number = decimal(text.removeSuffix("%").trim()) ?: return fail(ValueError.NotANumber)
        if (number < BigDecimal.ZERO || number > BigDecimal(100)) return fail(ValueError.OutOfRange)
        return ValueResult.Ok(FieldValue.Percent(number.toDouble()))
    }

    private fun score(type: FieldType.Score, text: String): ValueResult {
        val number = decimal(text) ?: return fail(ValueError.NotANumber)
        if (number < BigDecimal.ZERO || number > BigDecimal(type.max)) return fail(ValueError.OutOfRange)
        return ValueResult.Ok(FieldValue.Score(number.toDouble()))
    }

    private fun money(type: FieldType.Currency, text: String): ValueResult {
        val digits = text.replace(",", "")
        val number = decimal(digits) ?: return fail(ValueError.NotANumber)
        if (number < BigDecimal.ZERO) return fail(ValueError.OutOfRange)
        if (number.stripTrailingZeros().scale() > type.code.minorDigits) return fail(ValueError.TooManyDecimals)
        val minor = number.movePointRight(type.code.minorDigits).toBigIntegerExact().toLong()
        return ValueResult.Ok(FieldValue.Money(minor))
    }

    /** `[복숭아, 살구 잼, 자두]` → 세 항목. 괄호 안의 쉼표가 항목을 나눈다. */
    private fun items(text: String): ValueResult {
        if (!text.startsWith("[")) return fail(ValueError.BadList)
        if (!text.endsWith("]")) return fail(ValueError.Unclosed)
        val items = text.substring(1, text.lastIndex)
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (items.size > Limits.ITEMS_PER_LIST) return fail(ValueError.TooMany)
        return ValueResult.Ok(if (items.isEmpty()) FieldValue.Empty else FieldValue.Items(items))
    }

    /** `a=(1), 산지=(스코틀랜드, 스페이사이드)` → 두 쌍. 칸 수는 행×열 = 쌍×2. */
    private fun pairs(type: FieldType.Table, text: String): ValueResult {
        val pairs = mutableListOf<Pair<String, String>>()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == ',' || c.isWhitespace()) {
                i++
                continue
            }
            val eq = text.indexOf('=', i)
            if (eq < 0) return fail(ValueError.BadPair)
            val key = text.substring(i, eq).trim()
            if (key.isEmpty() || ',' in key || '(' in key) return fail(ValueError.BadPair)
            var open = eq + 1
            while (open < text.length && text[open].isWhitespace()) open++
            if (open >= text.length || text[open] != '(') return fail(ValueError.BadPair)
            val close = text.indexOf(')', open + 1)
            if (close < 0) return fail(ValueError.Unclosed)
            pairs += key to text.substring(open + 1, close).trim()
            i = close + 1
        }
        if (pairs.isEmpty()) return ValueResult.Ok(FieldValue.Empty)
        if (pairs.size != type.pairCount) return fail(ValueError.PairCount)
        // 양식에서 온 `키=()`만 있고 값을 하나도 안 적었으면 값 비움(2026-11-05).
        if (pairs.all { it.second.isEmpty() }) return ValueResult.Ok(FieldValue.Empty)
        return ValueResult.Ok(FieldValue.Pairs(pairs))
    }

    private fun decimal(text: String): BigDecimal? =
        if (Regex("""^-?\d+(\.\d+)?$""").matches(text)) BigDecimal(text) else null

    private fun fail(error: ValueError) = ValueResult.Error(error)
}

sealed interface ValueResult {
    data class Ok(val value: FieldValue) : ValueResult
    data class Error(val error: ValueError) : ValueResult
}

enum class ValueError(val code: String) {
    NotANumber("not_a_number"),
    OutOfRange("out_of_range"),
    TooManyDecimals("too_many_decimals"),
    Multiline("multiline"),
    BadList("bad_list"),
    BadPair("bad_pair"),
    Unclosed("unclosed"),
    TooMany("too_many"),
    PairCount("pair_count"),
    NotAUrl("not_a_url"),
    NotADate("not_a_date"),
}
