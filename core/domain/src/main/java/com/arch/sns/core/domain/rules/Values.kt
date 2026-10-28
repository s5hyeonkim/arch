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
            FieldType.Items -> items(text)
            FieldType.Percent -> percent(text)
            FieldType.Number -> decimal(text)?.let { ValueResult.Ok(FieldValue.Number(it.toDouble())) }
                ?: fail(ValueError.NotANumber)
            is FieldType.Score -> score(type, text)
            is FieldType.Currency -> money(type, text)
            is FieldType.Table -> pairs(type, text)
        }
    }

    /** parse의 반대. 값을 사람이 칸에 적는 글자로 되돌린다. parse(format(v)) == v */
    fun format(type: FieldType, value: FieldValue): String = when (value) {
        FieldValue.Empty -> ""
        is FieldValue.Text -> value.value
        is FieldValue.Items -> value.items.joinToString(", ") { "[$it]" }
        is FieldValue.Percent -> plain(value.value) + "%"
        is FieldValue.Number -> plain(value.value)
        is FieldValue.Score -> plain(value.value)
        is FieldValue.Money -> {
            val digits = (type as? FieldType.Currency)?.code?.minorDigits ?: 0
            BigDecimal.valueOf(value.minor, digits).toPlainString()
        }
        is FieldValue.Pairs -> value.pairs.joinToString(", ") { (k, v) -> "$k=($v)" }
    }

    private fun plain(number: Double): String = BigDecimal.valueOf(number).stripTrailingZeros().toPlainString()

    private fun text(text: String): ValueResult =
        if ('\n' in text) fail(ValueError.Multiline) else ValueResult.Ok(FieldValue.Text(text))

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

    /** `[복숭아], [살구, 잼]` → 두 항목. 괄호 안의 쉼표는 항목의 일부다. */
    private fun items(text: String): ValueResult {
        val items = mutableListOf<String>()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                c == ',' || c.isWhitespace() -> i++
                c == '[' -> {
                    val end = text.indexOf(']', i + 1)
                    if (end < 0) return fail(ValueError.Unclosed)
                    val item = text.substring(i + 1, end).trim()
                    if (item.isNotEmpty()) items += item
                    i = end + 1
                }
                else -> return fail(ValueError.BadList)
            }
        }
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
}
