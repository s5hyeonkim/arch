package com.arch.sns.core.ui

import com.arch.sns.core.domain.model.CurrencyCode
import com.arch.sns.core.domain.model.Field
import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.domain.model.FieldValue
import com.arch.sns.core.domain.rules.Values
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

/** 화면에 보이는 숫자·금액 문자열. 검색용 Values.format과 다르다. */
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
    is FieldValue.Date -> value.value
}

fun Field.rawForEdit(): String = Values.format(type, value)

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

/**
 * 모델 칸(문자열 값 + 고른 장소)을 화면용 장소 값으로. 장소 칸이 아니면 null.
 * 고른 장소가 없으면 이름만 있는 확인 안 된 장소.
 */
fun com.arch.sns.core.model.FilledField.placeValue(): FieldValue.Place? {
    if (form.kind != com.arch.sns.core.model.FieldKind.Place) return null
    val ref = place
    return if (ref != null) {
        FieldValue.Place(ref.name.ifBlank { value }, ref.kakaoId, ref.address.ifBlank { null }, ref.area.ifBlank { null }, ref.x, ref.y, ref.category.ifBlank { null })
    } else {
        FieldValue.Place(value.trim())
    }
}

/**
 * 모델 칸(문자열 값 + 가리킨 블록)을 화면용 블록 값으로. 블록 자료형 칸이 아니면 null.
 * 가리킨 블록이 없으면 글자만 있는 확인 안 된 블록.
 */
fun com.arch.sns.core.model.FilledField.blockRefValue(): FieldValue.BlockRef? {
    if (form.kind != com.arch.sns.core.model.FieldKind.BlockRef) return null
    val ref = blockRef
    return if (ref != null) {
        FieldValue.BlockRef(value.trim(), ref.blockId, ref.keyword.ifBlank { null }, ref.title.ifBlank { null }, ref.ownerId.ifBlank { null })
    } else {
        FieldValue.BlockRef(value.trim())
    }
}

/** 동네 표시: 시·구·동 중 뒤의 둘("성동구 성수동1가"). */
fun FieldValue.Place.neighborhood(): String? =
    area?.split(" ")?.filter { it.isNotBlank() }?.takeLast(2)?.joinToString(" ")?.ifBlank { null }
