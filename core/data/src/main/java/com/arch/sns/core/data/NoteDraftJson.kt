package com.arch.sns.core.data

import com.arch.sns.core.model.DraftFrame
import com.arch.sns.core.model.FieldForm
import com.arch.sns.core.model.FieldKind
import com.arch.sns.core.model.FilledField
import com.arch.sns.core.model.NoteDraft
import com.arch.sns.core.model.Visibility

data class StoredNote(
    val draft: NoteDraft,
    val links: List<Pair<String, String>>,
    val mode: String = "Inline",
    val source: String = "draft",
)

/**
 * `composer_draft.state` / SavedStateHandle 공용 직렬화.
 * schemaVersion은 테이블 칼럼과 맞추고, JSON에도 남겨 읽기 검증에 쓴다.
 */
object NoteDraftJson {
    const val SCHEMA_VERSION = 1

    fun encode(
        draft: NoteDraft,
        links: List<Pair<String, String>>,
        mode: String = "Inline",
        source: String = "draft",
    ): String = buildString {
        append('{')
        append("\"schemaVersion\":$SCHEMA_VERSION,")
        append("\"mode\":${mode.quoted()},")
        append("\"source\":${source.quoted()},")
        append("\"title\":${draft.title.quoted()},")
        append("\"body\":${draft.body.quoted()},")
        append("\"visibility\":${draft.visibility.name.quoted()},")
        append("\"frames\":[")
        draft.frames.forEachIndexed { index, frame ->
            if (index > 0) append(',')
            append(frame.encoded())
        }
        append("],\"links\":[")
        links.forEachIndexed { index, link ->
            if (index > 0) append(',')
            append("{\"id\":${link.first.quoted()},\"keyword\":${link.second.quoted()}}")
        }
        append("],\"places\":[")
        draft.places.forEachIndexed { index, p ->
            if (index > 0) append(',')
            append("{\"name\":${p.name.quoted()},\"kakaoId\":${p.kakaoId.quoted()},\"address\":${p.address.quoted()},")
            append("\"area\":${p.area.quoted()},\"category\":${p.category.quoted()}")
            p.x?.let { append(",\"x\":$it") }
            p.y?.let { append(",\"y\":$it") }
            append('}')
        }
        append("]}")
    }

    fun decode(text: String): StoredNote? = runCatching {
        val root = Json.parse(text).asObj()
        if ("frames" !in root) return null
        StoredNote(
            draft = NoteDraft(
                title = root.str("title"),
                body = root.str("body"),
                visibility = Visibility.valueOf(root.str("visibility")),
                frames = root.objects("frames").map { it.frame() },
                places = if ("places" in root) {
                    root.objects("places").mapNotNull { p ->
                        val name = p.optStr("name") ?: return@mapNotNull null
                        val id = p.optStr("kakaoId") ?: return@mapNotNull null
                        com.arch.sns.core.model.PlaceRef(
                            name = name,
                            kakaoId = id,
                            address = p.optStr("address").orEmpty(),
                            area = p.optStr("area").orEmpty(),
                            x = (p["x"] as? Number)?.toDouble(),
                            y = (p["y"] as? Number)?.toDouble(),
                            category = p.optStr("category").orEmpty(),
                        )
                    }
                } else {
                    emptyList()
                },
            ),
            links = root.objects("links").map { it.str("id") to it.str("keyword") },
            mode = root.optStr("mode") ?: "Inline",
            source = root.optStr("source") ?: "draft",
        )
    }.getOrNull()
}

private fun DraftFrame.encoded(): String = when (this) {
    is DraftFrame.Photo ->
        "{\"type\":\"photo\",\"id\":${id.quoted()},\"photoKey\":${photoKey.quoted()},\"caption\":${caption.quoted()}}"
    is DraftFrame.Block -> buildString {
        append("{\"type\":\"block\",\"id\":${id.quoted()},\"keyword\":${keyword.quoted()},")
        append("\"title\":${title.quoted()},\"linked\":$linked,\"fields\":[")
        fields.forEachIndexed { index, field ->
            if (index > 0) append(',')
            append(field.encoded())
        }
        append("]}")
    }
}

private fun FilledField.encoded(): String = buildString {
    append("{\"key\":${form.key.quoted()},\"kind\":${form.kind.name.quoted()},\"value\":${value.quoted()}")
    form.scoreMax?.let { append(",\"scoreMax\":$it") }
    form.rows?.let { append(",\"rows\":$it") }
    form.cols?.let { append(",\"cols\":$it") }
    form.unit?.let { append(",\"unit\":${it.quoted()}") }
    append('}')
}

private fun JsonMap.frame(): DraftFrame = when (str("type")) {
    "photo" -> DraftFrame.Photo(id = str("id"), photoKey = str("photoKey"), caption = optStr("caption").orEmpty())
    "block" -> DraftFrame.Block(
        id = str("id"),
        keyword = str("keyword"),
        fields = objects("fields").map { it.field() },
        title = optStr("title").orEmpty(),
        linked = this["linked"] as Boolean? ?: false,
    )
    else -> error(this["type"].toString())
}

private fun JsonMap.field(): FilledField = FilledField(
    form = FieldForm(
        key = str("key"),
        kind = FieldKind.valueOf(str("kind")),
        scoreMax = optInt("scoreMax"),
        rows = optInt("rows"),
        cols = optInt("cols"),
        unit = optStr("unit"),
    ),
    value = optStr("value").orEmpty(),
)

private fun String.quoted(): String = buildString {
    append('"')
    for (char in this@quoted) {
        when (char) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> append(char)
        }
    }
    append('"')
}

private typealias JsonMap = Map<String, Any?>

@Suppress("UNCHECKED_CAST") // 파서가 준 JSON 맵을 그대로 읽는다.
private fun Any?.asObj(): JsonMap = this as JsonMap

private fun JsonMap.str(key: String): String = this[key] as String

private fun JsonMap.optStr(key: String): String? = this[key] as String?

private fun JsonMap.optInt(key: String): Int? = (this[key] as Number?)?.toInt()

@Suppress("UNCHECKED_CAST") // 파서가 준 JSON 배열(맵 목록)을 그대로 읽는다.
private fun JsonMap.objects(key: String): List<JsonMap> =
    (this[key] as List<*>?)?.map { it as JsonMap } ?: emptyList()
