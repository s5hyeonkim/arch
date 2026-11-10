package com.arch.sns.core.data

import com.arch.sns.core.domain.composer.PublishField
import com.arch.sns.core.domain.model.CurrencyCode
import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.domain.model.FieldValue
import com.arch.sns.core.domain.rules.Values
import com.arch.sns.core.model.FieldForm
import com.arch.sns.core.model.FieldKind
import com.arch.sns.core.model.FilledField
import com.arch.sns.core.model.PlaceRef
import com.arch.sns.core.model.BlockRefData

internal fun FieldForm.toFieldType(): FieldType = when (kind) {
    FieldKind.Text -> FieldType.Text
    FieldKind.Link -> FieldType.Link
    FieldKind.List -> FieldType.Items
    FieldKind.Percent -> FieldType.Percent
    FieldKind.Number -> FieldType.Number
    FieldKind.Score -> FieldType.Score(scoreMax ?: 5)
    FieldKind.Currency -> FieldType.Currency(CurrencyCode.fromLabel(unit.orEmpty()) ?: CurrencyCode.KRW)
    FieldKind.Table -> FieldType.Table(rows ?: 2, cols ?: 4)
    FieldKind.Place -> FieldType.Place
    FieldKind.BlockRef -> FieldType.BlockRef
    FieldKind.Date -> FieldType.Date
}

internal fun FilledField.toPublishField(): PublishField {
    val type = form.toFieldType()
    val parsed = Values.parse(type, value)
    val fieldValue = (parsed as? com.arch.sns.core.domain.rules.ValueResult.Ok)?.value
        ?: if (value.isBlank()) FieldValue.Empty else FieldValue.Text(value)
    // 장소는 고른 장소(주소·좌표)를 붙인다.
    val withPlace = when (fieldValue) {
        is FieldValue.Place -> place?.toValue() ?: fieldValue
        // 블록 자료형은 가리킨 블록(id·원작자)을 붙인다.
        is FieldValue.BlockRef -> blockRef?.toValue(value) ?: fieldValue
        else -> fieldValue
    }
    return PublishField(form.key, type, withPlace.takeUnless { it is FieldValue.Empty })
}

/** 고른 장소(모델) ↔ 장소 값(도메인). */
fun PlaceRef.toValue(): FieldValue.Place =
    FieldValue.Place(name, kakaoId, address.ifBlank { null }, area.ifBlank { null }, x, y, category.ifBlank { null })

fun FieldValue.Place.toRef(): PlaceRef? = kakaoId?.let {
    PlaceRef(name = name, kakaoId = it, address = address.orEmpty(), area = area.orEmpty(), x = x, y = y, category = category.orEmpty())
}

/** 가리킨 블록(모델) ↔ 블록 값(도메인). [label]은 칸 글자. */
fun BlockRefData.toValue(label: String): FieldValue.BlockRef =
    FieldValue.BlockRef(label, blockId, keyword.ifBlank { null }, title.ifBlank { null }, ownerId.ifBlank { null })

fun FieldValue.BlockRef.toRef(): BlockRefData? = blockId?.let {
    BlockRefData(blockId = it, keyword = keyword.orEmpty(), title = title.orEmpty(), ownerId = ownerId.orEmpty())
}

internal fun PublishField.toFilledField(): FilledField {
    val form = when (val t = type) {
        FieldType.Text -> FieldForm(key, FieldKind.Text)
        FieldType.Link -> FieldForm(key, FieldKind.Link)
        FieldType.Items -> FieldForm(key, FieldKind.List)
        FieldType.Percent -> FieldForm(key, FieldKind.Percent)
        FieldType.Number -> FieldForm(key, FieldKind.Number)
        is FieldType.Score -> FieldForm(key, FieldKind.Score, scoreMax = t.max)
        is FieldType.Currency -> FieldForm(key, FieldKind.Currency, unit = t.code.label)
        is FieldType.Table -> FieldForm(key, FieldKind.Table, rows = t.rows, cols = t.cols)
        FieldType.Place -> FieldForm(key, FieldKind.Place)
        FieldType.BlockRef -> FieldForm(key, FieldKind.BlockRef)
        FieldType.Date -> FieldForm(key, FieldKind.Date)
    }
    val raw = when (val v = value) {
        null, FieldValue.Empty -> ""
        is FieldValue -> Values.format(type, v)
        else -> v.toString()
    }
    return FilledField(
        form,
        raw,
        place = (value as? FieldValue.Place)?.toRef(),
        blockRef = (value as? FieldValue.BlockRef)?.toRef(),
    )
}

internal fun PublishField.toWireMap(): Map<String, Any?> = mapOf(
    "key" to key,
    "type" to type.toWireMap(),
    "value" to value.toWireValue(),
)

internal fun FieldType.toWireMap(): Map<String, Any?> = when (this) {
    FieldType.Text -> mapOf("kind" to "text")
    FieldType.Link -> mapOf("kind" to "url")
    FieldType.Items -> mapOf("kind" to "items")
    FieldType.Percent -> mapOf("kind" to "percent")
    FieldType.Number -> mapOf("kind" to "number")
    is FieldType.Score -> mapOf("kind" to "score", "max" to max)
    is FieldType.Currency -> mapOf("kind" to "money", "code" to code.name)
    is FieldType.Table -> mapOf("kind" to "table", "rows" to rows, "cols" to cols)
    FieldType.Place -> mapOf("kind" to "place")
    FieldType.BlockRef -> mapOf("kind" to "block")
    FieldType.Date -> mapOf("kind" to "date")
}

private fun Any?.toWireValue(): Any? = when (this) {
    null -> null
    is FieldValue.Text -> value
    is FieldValue.Link -> href
    is FieldValue.Items -> items
    is FieldValue.Percent -> value
    is FieldValue.Number -> value
    is FieldValue.Score -> value
    is FieldValue.Money -> minor
    is FieldValue.Pairs -> pairs.map { mapOf("k" to it.first, "v" to it.second) }
    is FieldValue.Place -> placeWire()
    is FieldValue.BlockRef -> blockRefWire()
    is FieldValue.Date -> value
    is FieldValue.Empty -> null
    is String, is Number, is Boolean, is List<*>, is Map<*, *> -> this
    else -> toString()
}

@Suppress("UNCHECKED_CAST")
internal fun parseWireFields(raw: Any?): List<PublishField> {
    val list = raw as? List<*> ?: return emptyList()
    return list.mapNotNull { entry ->
        val map = entry as? Map<*, *> ?: return@mapNotNull null
        val key = map["key"] as? String ?: return@mapNotNull null
        val typeMap = map["type"] as? Map<*, *> ?: return@mapNotNull null
        val type = typeMap.toFieldType() ?: return@mapNotNull null
        // 고치기 전에 발행된 빈 칸은 "Empty" 글자로 저장돼 있다. 빈 칸으로 읽는다.
        val wire = map["value"].takeUnless { it == "Empty" }
        val value = wire.fromWireValue(type)
        PublishField(key, type, value)
    }
}

internal fun Map<*, *>.toFieldType(): FieldType? = when (this["kind"] as? String) {
    "text" -> FieldType.Text
    "url", "link" -> FieldType.Link
    "items" -> FieldType.Items
    "pct", "percent" -> FieldType.Percent
    "num", "number" -> FieldType.Number
    "score" -> FieldType.Score((this["max"] as? Number)?.toInt() ?: 5)
    "money" -> {
        val code = (this["code"] as? String)?.let { runCatching { CurrencyCode.valueOf(it) }.getOrNull() }
            ?: CurrencyCode.KRW
        FieldType.Currency(code)
    }
    "place" -> FieldType.Place
    "block" -> FieldType.BlockRef
    "pairs", "table" -> FieldType.Table(
        (this["rows"] as? Number)?.toInt() ?: 2,
        (this["cols"] as? Number)?.toInt() ?: 4,
    )
    "date" -> FieldType.Date
    else -> null
}

@Suppress("UNCHECKED_CAST")
private fun Any?.fromWireValue(type: FieldType): Any? = when (this) {
    null -> null
    is String -> when (type) {
        FieldType.Text -> FieldValue.Text(this)
        FieldType.Link -> FieldValue.Link(this)
        FieldType.Place -> FieldValue.Place(this)
        FieldType.BlockRef -> FieldValue.BlockRef(this)
        // 날짜(2026-11-10): `YYYY/MM/DD`(예전 `-`도 받는다).
        FieldType.Date -> FieldValue.Date(com.arch.sns.core.domain.rules.Values.date(this) ?: this)
        else -> this
    }
    is Map<*, *> -> when (type) {
        FieldType.Place -> placeFromWire(this)
        FieldType.BlockRef -> blockRefFromWire(this)
        else -> this
    }
    is Number -> when (type) {
        FieldType.Percent -> FieldValue.Percent(toDouble())
        FieldType.Number -> FieldValue.Number(toDouble())
        is FieldType.Score -> FieldValue.Score(toDouble())
        is FieldType.Currency -> FieldValue.Money(toLong())
        else -> toDouble()
    }
    is List<*> -> when (type) {
        FieldType.Items -> FieldValue.Items(mapNotNull { it as? String })
        is FieldType.Table -> FieldValue.Pairs(
            mapNotNull { row ->
                val m = row as? Map<*, *> ?: return@mapNotNull null
                val k = m["k"] as? String ?: return@mapNotNull null
                val v = m["v"] as? String ?: ""
                k to v
            },
        )
        else -> this
    }
    else -> this
}

/** db.md의 place 값 {name, kakaoId?, address?, area?, x?, y?, category?}. */
internal fun FieldValue.Place.placeWire(): Map<String, Any?> = buildMap {
    put("name", name)
    kakaoId?.let { put("kakaoId", it) }
    address?.let { put("address", it) }
    area?.let { put("area", it) }
    x?.let { put("x", it) }
    y?.let { put("y", it) }
    category?.let { put("category", it) }
}

/** db.md의 block 값 {label, blockId?, keyword?, title?, ownerId?}. */
internal fun FieldValue.BlockRef.blockRefWire(): Map<String, Any?> = buildMap {
    put("label", label)
    blockId?.let { put("blockId", it) }
    keyword?.let { put("keyword", it) }
    title?.let { put("title", it) }
    ownerId?.let { put("ownerId", it) }
}

internal fun blockRefFromWire(map: Map<*, *>): FieldValue? {
    val label = (map["label"] as? String)?.trim().orEmpty()
    if (label.isEmpty()) return null
    return FieldValue.BlockRef(
        label = label,
        blockId = map["blockId"] as? String,
        keyword = map["keyword"] as? String,
        title = map["title"] as? String,
        ownerId = map["ownerId"] as? String,
    )
}

internal fun placeFromWire(map: Map<*, *>): FieldValue? {
    val name = (map["name"] as? String)?.trim().orEmpty()
    if (name.isEmpty()) return null
    return FieldValue.Place(
        name = name,
        kakaoId = map["kakaoId"] as? String,
        address = map["address"] as? String,
        area = map["area"] as? String,
        x = (map["x"] as? Number)?.toDouble(),
        y = (map["y"] as? Number)?.toDouble(),
        category = map["category"] as? String,
    )
}

/** 블록 시트의 "양식 저장"(2026-11-06): 블록의 키와 자료형(값은 빼고), 표 키는 남긴다. */
fun com.arch.sns.core.domain.composer.BlockDetail.toTemplateFields(): List<FieldForm> =
    fields.map { field ->
        val form = field.toFilledField().form
        val tableKeys = (field.value as? FieldValue.Pairs)?.pairs?.map { it.first }?.filter { it.isNotBlank() }?.distinct().orEmpty()
        if (tableKeys.isEmpty()) form else form.copy(tableKeys = tableKeys)
    }
