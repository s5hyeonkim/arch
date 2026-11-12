package com.arch.sns.core.ui

import com.arch.sns.core.domain.model.CurrencyCode
import com.arch.sns.core.domain.model.Field
import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.domain.model.FieldValue
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

/** 화면에 보이는 숫자·금액 문자열. */
fun Field.displayText(): String = when (val value = value) {
    FieldValue.Empty -> ""
    is FieldValue.Text -> value.value
    is FieldValue.Link -> value.href
    is FieldValue.Items -> value.items.joinToString(", ")
    is FieldValue.Percent -> formatNumber(value.value) + "%"
    is FieldValue.Number -> formatNumber(value.value)
    is FieldValue.Score -> {
        val max = (type as? FieldType.Score)?.max
        if (max != null) "${formatNumber(value.value)} / $max" else formatNumber(value.value)
    }
    is FieldValue.Money -> formatMoney(value.minor, type as? FieldType.Currency)
    is FieldValue.Pairs -> value.pairs.joinToString(", ") { (k, v) -> "$k=$v" }
    is FieldValue.Place -> value.name
    is FieldValue.BlockRef -> value.label
    is FieldValue.Date -> com.arch.sns.core.domain.rules.Values.periodLabel(value.value).replace("~", " ~ ")
}

private fun formatNumber(value: Double): String =
    BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()

private fun formatMoney(minor: Long, currency: FieldType.Currency?): String {
    val code = currency?.code ?: CurrencyCode.KRW
    val major = BigDecimal.valueOf(minor, code.minorDigits)
    val grouped = NumberFormat.getNumberInstance(Locale.KOREA).apply {
        maximumFractionDigits = code.minorDigits
        minimumFractionDigits = if (code.minorDigits == 0) 0 else code.minorDigits
    }.format(major)
    return when (code) {
        CurrencyCode.KRW -> "${grouped}원"
        CurrencyCode.JPY -> "${grouped}엔"
        CurrencyCode.USD -> "$$grouped"
        CurrencyCode.EUR -> "€$grouped"
        CurrencyCode.CNY -> "${grouped}위안"
    }
}

/** 동네 표시: 시·구·동 중 뒤의 둘("성동구 성수동1가"). */
fun FieldValue.Place.neighborhood(): String? =
    area?.split(" ")?.filter { it.isNotBlank() }?.takeLast(2)?.joinToString(" ")?.ifBlank { null }
