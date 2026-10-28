package com.arch.sns.core.data

import com.arch.sns.core.model.DraftFrame
import com.arch.sns.core.model.FieldForm
import com.arch.sns.core.model.FieldKind
import com.arch.sns.core.model.FilledField
import com.arch.sns.core.model.NoteDraft
import com.arch.sns.core.model.Visibility

internal data class StoredNote(
    val draft: NoteDraft,
    val links: List<Pair<String, String>>,
)

internal object NoteDraftJson {
    fun encode(draft: NoteDraft, links: List<Pair<String, String>>): String = buildString {
        append('{')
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
            ),
            links = root.objects("links").map { it.str("id") to it.str("keyword") },
        )
    }.getOrNull()
}

private fun DraftFrame.encoded(): String = when (this) {
    is DraftFrame.Photo ->
        "{\"type\":\"photo\",\"id\":${id.quoted()},\"photoKey\":${photoKey.quoted()}}"
    is DraftFrame.Block -> buildString {
        append("{\"type\":\"block\",\"id\":${id.quoted()},\"keyword\":${keyword.quoted()},")
        append("\"linked\":$linked,\"fields\":[")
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
    "photo" -> DraftFrame.Photo(id = str("id"), photoKey = str("photoKey"))
    "block" -> DraftFrame.Block(
        id = str("id"),
        keyword = str("keyword"),
        fields = objects("fields").map { it.field() },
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

private fun Any?.asObj(): JsonMap = this as JsonMap

private fun JsonMap.str(key: String): String = this[key] as String

private fun JsonMap.optStr(key: String): String? = this[key] as String?

private fun JsonMap.optInt(key: String): Int? = (this[key] as Number?)?.toInt()

private fun JsonMap.objects(key: String): List<JsonMap> =
    (this[key] as List<*>?)?.map { it as JsonMap } ?: emptyList()
