package com.arch.sns.core.model

private sealed interface ParsedField {
    data class Kept(val field: FilledField) : ParsedField
    data object Discard : ParsedField
}

data class LinkRef(
    val keyword: String,
    val name: String,
)

data class ClosedInlineBlock(
    val keyword: String,
    val fields: List<FilledField>,
    val body: String,
    val links: List<LinkRef> = emptyList(),
)

data class BodyEdit(
    val body: String,
    val links: List<LinkRef>,
    val unseenKeyword: String? = null,
)

object InlineGrammar {
    fun editBody(before: String, after: String, forms: List<CuratorForm>): BodyEdit {
        val expanded = expandCalledKeyword(before, after, forms)
        return consumeCompletedLinks(expanded.body).copy(unseenKeyword = expanded.unseenKeyword)
    }

    fun applyForm(text: String, keyword: String, fields: List<FieldForm>): String {
        if (fields.isEmpty()) return text
        val lines = text.split('\n').toMutableList()
        val index = lines.indexOfLast { bareKeyword(it) == keyword }
        if (index < 0) return text
        lines.addAll(index + 1, fields.map { field -> "#${field.key}:${field.typeLabel} " })
        return lines.joinToString("\n")
    }

    fun closedBlock(text: String): ClosedInlineBlock? = firstBlock(text, closeOnEnd = false)

    fun openBlock(text: String): ClosedInlineBlock? = firstBlock(text, closeOnEnd = true)

    fun render(keyword: String, fields: List<FilledField>, links: List<LinkRef> = emptyList()): String = buildString {
        append('@')
        append(keyword)
        fields.forEach { field ->
            append('\n')
            append('#')
            append(field.form.key)
            append(':')
            append(field.form.typeLabel)
            if (field.value.isNotEmpty()) {
                append(' ')
                append(field.value)
            }
        }
        links.forEach { link ->
            append('\n')
            append('@')
            append(link.keyword)
            append(":링크")
            if (link.name.isNotEmpty()) {
                append(' ')
                append(link.name)
            }
        }
    }

    private fun expandCalledKeyword(before: String, after: String, forms: List<CuratorForm>): BodyEdit {
        val at = insertedNewline(before, after) ?: return BodyEdit(after, emptyList())
        val lineStart = after.lastIndexOf('\n', at - 1).let { if (it < 0) 0 else it + 1 }
        val keyword = bareKeyword(after.substring(lineStart, at)) ?: return BodyEdit(after, emptyList())
        val rest = after.substring(at + 1)
        if (rest.startsWith("#")) return BodyEdit(after, emptyList())
        val form = forms.find { it.keyword == keyword }
            ?: return BodyEdit(after, emptyList(), unseenKeyword = keyword)
        val lines = form.fields.joinToString("\n") { field -> "#${field.key}:${field.typeLabel} " }
        val filled = if (lines.isEmpty()) after else after.substring(0, at + 1) + lines + "\n" + rest
        return BodyEdit(filled, emptyList())
    }

    private fun consumeCompletedLinks(text: String): BodyEdit {
        if (text.isEmpty()) return BodyEdit(text, emptyList())
        val completeThrough = if (text.endsWith('\n')) text.length else text.lastIndexOf('\n').let { if (it < 0) 0 else it }
        if (completeThrough == 0) return BodyEdit(text, emptyList())
        val head = text.substring(0, completeThrough)
        val tail = text.substring(completeThrough)
        val links = mutableListOf<LinkRef>()
        val kept = head.split('\n').mapNotNull { line ->
            val link = parseLink(line)
            if (link == null) line else {
                links += link
                null
            }
        }
        return BodyEdit(kept.joinToString("\n") + tail, links)
    }

    private fun firstBlock(text: String, closeOnEnd: Boolean): ClosedInlineBlock? {
        val lines = text.split('\n')
        var index = 0
        while (index < lines.size) {
            if (keywordLine(lines[index]) == null) {
                index++
                continue
            }
            scan(lines, index, closeOnEnd)?.let { return it }
            index++
        }
        return null
    }

    private fun scan(lines: List<String>, start: Int, closeOnEnd: Boolean): ClosedInlineBlock? {
        val opened = keywordLine(lines[start]) ?: return null
        val fields = mutableListOf<FilledField>()
        val links = mutableListOf<LinkRef>()
        val kept = mutableListOf<String>()
        when (val first = opened.second) {
            is ParsedField.Kept -> fields += first.field
            ParsedField.Discard -> Unit
            null -> Unit
        }
        var blanks = 0
        var index = start + 1
        while (index < lines.size) {
            val line = lines[index]
            if (line.isBlank()) {
                blanks++
                if (blanks >= 2) {
                    return finish(lines, start, index + 1, opened.first, fields, kept, links)
                }
                index++
                continue
            }
            blanks = 0
            val link = parseLink(line)
            if (link != null) {
                links += link
                index++
                continue
            }
            when (val parsed = parseField(line)) {
                is ParsedField.Kept -> putField(fields, parsed.field)
                ParsedField.Discard -> Unit
                null -> if (keywordLine(line) == null) kept += line else return null
            }
            index++
        }
        if (!closeOnEnd) return null
        return finish(lines, start, lines.size, opened.first, fields, kept, links)
    }

    private fun finish(
        lines: List<String>,
        start: Int,
        end: Int,
        keyword: String,
        fields: List<FilledField>,
        kept: List<String>,
        links: List<LinkRef>,
    ): ClosedInlineBlock {
        val before = lines.subList(0, start).dropLastWhile { it.isBlank() }
        val after = if (end < lines.size) lines.subList(end, lines.size).dropWhile { it.isBlank() } else emptyList()
        return ClosedInlineBlock(
            keyword = keyword,
            fields = fields,
            body = (before + kept + after).joinToString("\n").trim(),
            links = links,
        )
    }

    private fun putField(fields: MutableList<FilledField>, field: FilledField) {
        val existing = fields.indexOfFirst { it.form.key == field.form.key }
        if (existing >= 0) fields[existing] = field else fields += field
    }

    private fun insertedNewline(before: String, after: String): Int? {
        if (after.length != before.length + 1) return null
        val at = before.indices.firstOrNull { before[it] != after[it] } ?: before.length
        if (at > after.lastIndex || after[at] != '\n') return null
        if (after.removeRange(at, at + 1) != before) return null
        return at
    }

    private fun bareKeyword(line: String): String? =
        Regex("""^@([^\s:#]+)$""").matchEntire(line.trim())?.groupValues?.get(1)

    private fun keywordLine(line: String): Pair<String, ParsedField?>? {
        val match = Regex("""^@([^\s:#]+)(?:\s+(#.*))?$""").matchEntire(line.trim()) ?: return null
        val rawField = match.groupValues[2]
        if (rawField.isEmpty()) return match.groupValues[1] to null
        val parsed = parseField(rawField) ?: return null
        return match.groupValues[1] to parsed
    }

    private fun parseLink(line: String): LinkRef? {
        val match = Regex("""^@([^\s:#]+):링크(?:\s+(.*))?$""").matchEntire(line.trim()) ?: return null
        return LinkRef(match.groupValues[1], match.groupValues[2].trim())
    }

    private fun parseField(line: String): ParsedField? {
        val match = Regex("""^#([^:#]*):(\S+)(?:\s+(.*))?$""").matchEntire(line.trim()) ?: return null
        val key = match.groupValues[1].trim()
        if (key.isEmpty()) return ParsedField.Discard
        val type = match.groupValues[2]
        val value = match.groupValues.getOrNull(3).orEmpty().trim()
        val form = formFor(key, type) ?: return null
        return ParsedField.Kept(FilledField(form, value))
    }

    private fun formFor(key: String, type: String): FieldForm? = when {
        type == "텍스트" -> FieldForm(key, FieldKind.Text)
        type == "리스트" -> FieldForm(key, FieldKind.List)
        type == "백분율" -> FieldForm(key, FieldKind.Percent)
        type == "숫자" -> FieldForm(key, FieldKind.Number)
        type == "링크" -> FieldForm(key, FieldKind.Link)
        type.startsWith("점수(") && type.endsWith(")") ->
            FieldForm(key, FieldKind.Score, scoreMax = type.removePrefix("점수(").removeSuffix(")").toIntOrNull())
        type.startsWith("통화(") && type.endsWith(")") ->
            FieldForm(key, FieldKind.Currency, unit = type.removePrefix("통화(").removeSuffix(")"))
        type.startsWith("테이블(") && type.endsWith(")") -> {
            val size = type.removePrefix("테이블(").removeSuffix(")").split("*")
            FieldForm(
                key,
                FieldKind.Table,
                rows = size.getOrNull(0)?.toIntOrNull(),
                cols = size.getOrNull(1)?.toIntOrNull(),
            )
        }
        else -> null
    }
}
