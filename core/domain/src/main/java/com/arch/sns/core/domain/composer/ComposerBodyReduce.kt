package com.arch.sns.core.domain.composer

import com.arch.sns.core.domain.grammar.Close
import com.arch.sns.core.domain.grammar.Grammar
import com.arch.sns.core.domain.grammar.Segment
import com.arch.sns.core.domain.model.Template
import com.arch.sns.core.domain.model.TemplateField
import com.arch.sns.core.domain.model.UserId
import com.arch.sns.core.domain.rules.Limits
import com.arch.sns.core.domain.rules.RawField
import com.arch.sns.core.domain.rules.takeCodePoints

internal fun editBody(state: ComposerState, next: String): ReduceResult {
    if (state.mode == WritingMode.Block && state.editing != null) {
        return ok(state.copy(body = next.takeCodePoints(Limits.POST_BODY), problems = emptyList()))
    }
    val capped = dropTemplateOfChangedHead(state, next.takeCodePoints(Limits.POST_BODY))
    val expanded = expandKnownTemplate(state.body, capped, state.templates)
    var nextState = state.copy(body = expanded.body, problems = emptyList())
    if (expanded.openSheet != null) {
        nextState = absorbOpenBlock(nextState)
        return ok(nextState, ComposerEffect.OpenTemplateSheet(expanded.openSheet))
    }
    // 줄 규칙(닫기·링크)은 엔터를 쳤을 때만 본다(명세). 글자를 치는 중에 판단하면,
    // 타이틀이 비어 막혔다가 타이틀을 한 글자 치는 순간 닫힌 줄이 남아 있어 바로 발행돼 버린다.
    val enterTyped = expanded.body.count { it == '\n' } > state.body.count { it == '\n' }
    if (!enterTyped) {
        return openInBlockMode(nextState)
    }
    val withLinks = consumeLinkLines(nextState, nextState.body)
    val closed = firstClosed(withLinks.state.body)
    if (closed != null) {
        return beginClose(
            withLinks.state,
            EditingBlock(closed.keyword, closed.title, closed.fields),
            undoBody = withLinks.state.body,
            remainingBody = remainingAfter(withLinks.state.body, closed),
            frameId = withLinks.state.editingFrameId,
        )
    }
    val opened = openInBlockMode(withLinks.state)
    return ReduceResult(opened.state, withLinks.effects + opened.effects)
}

/**
 * 블록 모드에서 `@키워드` 뒤에 띄어쓰기나 엔터를 치면 그 자리에서 블록 카드를 연다.
 * 치는 중인 `@시`처럼 끝나지 않은 줄은 열지 않는다. 양식이 없는 키워드면 빈 카드로 연다.
 */
internal fun openInBlockMode(state: ComposerState): ReduceResult {
    val absorbed = absorbOpenBlock(state)
    val editing = absorbed.editing
    if (editing == null || state.editing != null) return ok(absorbed)
    val template = absorbed.templates.find { it.keyword == editing.keyword }
    if (template != null && editing.fields.isEmpty()) {
        return ok(absorbed.copy(editing = editing.copy(fields = template.fields.map { RawField(it.key, it.type.label, it.startRaw) })))
    }
    return ok(absorbed)
}

/** 블록 모드인데 칸 편집이 없으면 본문의 열린 문법을 editing으로 옮긴다. `@` 줄이 끝난 것만. */
internal fun absorbOpenBlock(state: ComposerState): ComposerState {
    if (state.mode != WritingMode.Block || state.editing != null) return state
    val open = Grammar.parse(state.body)
        .filterIsInstance<Segment.Block>()
        .firstOrNull { it.close == Close.Open && headFinished(state.body, it) }
        ?: return state
    return state.copy(
        editing = EditingBlock(open.keyword, open.title, open.fields),
        body = remainingAfter(state.body, open),
    )
}

/** `@키워드` 줄 뒤에 띄어쓰기나 엔터가 있으면 끝난 줄. */
internal fun headFinished(body: String, block: Segment.Block): Boolean {
    val lines = body.split('\n')
    return block.startLine < lines.lastIndex || lines[block.startLine].endsWith(" ")
}

internal data class ExpandedBody(val body: String, val openSheet: String? = null)

internal fun expandKnownTemplate(before: String, after: String, templates: List<Template>): ExpandedBody {
    val at = newlineBreak(before, after) ?: return ExpandedBody(after)
    val lineStart = after.lastIndexOf('\n', at - 1).let { if (it < 0) 0 else it + 1 }
    val line = after.substring(lineStart, at).trim()
    if (!line.startsWith("@") || line.length < 2 || !Character.isLetter(line.codePointAt(1))) {
        return ExpandedBody(after)
    }
    if (':' in line) return ExpandedBody(after)
    // 인라인 블록이 열려 있는 동안 친 `@` 줄은 새 블록이 아니라 기존 블록 링크다(2026-11-06).
    // 양식을 펼치지 않는다. 그 줄은 엔터 뒤 링크로 처리된다(consumeLinkLines).
    val lineIndex = after.substring(0, lineStart).count { it == '\n' }
    val open = Grammar.parse(before).filterIsInstance<Segment.Block>().firstOrNull { it.close == Close.Open }
    if (open != null && open.startLine < lineIndex) return ExpandedBody(after)
    val keyword = line.drop(1).takeWhile { !it.isWhitespace() }
    val titlePart = line.drop(1 + keyword.length).trim()
    // 양식 부르기: `@키워드`만 있거나 `@키워드 타이틀` 뒤 빈 줄
    if (keyword.isEmpty()) return ExpandedBody(after)
    val rest = after.substring(at + 1)
    if (rest.startsWith("#")) return ExpandedBody(after)
    // 양식이 없는 키워드면 아무것도 넣지 않는다. 칸은 `#키:자료형`으로 직접 쓴다(양식 시트 없음).
    val template = templates.find { it.keyword == keyword }
        ?: return ExpandedBody(after)
    if (titlePart.isNotEmpty() && rest.isNotBlank()) return ExpandedBody(after)
    val lines = Grammar.templateLines(template.fields).joinToString("\n")
    val filled = if (lines.isEmpty()) after else after.substring(0, at + 1) + lines + "\n" + rest
    return ExpandedBody(filled)
}

/** 줄바꿈이 새로 들어간 위치. IME가 글자와 엔터를 한 번에 넣어도 잡는다. */
internal fun newlineBreak(before: String, after: String): Int? {
    if (after.length == before.length + 1) {
        val at = before.indices.firstOrNull { before[it] != after[it] } ?: before.length
        if (at <= after.lastIndex && after[at] == '\n' && after.removeRange(at, at + 1) == before) return at
        return null
    }
    if (!after.endsWith('\n') || before.endsWith('\n')) return null
    val without = after.dropLast(1)
    if (!without.startsWith(before)) return null
    if ('\n' in without.removePrefix(before)) return null
    return without.length
}

internal fun dropTemplateOfChangedHead(state: ComposerState, next: String): String {
    if (state.mode != WritingMode.Inline) return next
    val before = state.body.split('\n')
    val after = next.split('\n')
    // 바뀐 구간: 앞뒤로 같은 줄을 걷어낸 가운데.
    var head = 0
    while (head < before.size && head < after.size && before[head] == after[head]) head++
    var tail = 0
    while (tail < before.size - head && tail < after.size - head &&
        before[before.size - 1 - tail] == after[after.size - 1 - tail]
    ) tail++
    val changedEnd = before.size - tail // 바뀐 구간 끝(제외)
    // 바뀐 것이 `@` 줄 하나뿐일 때만(키워드를 한 글자씩 지워 `@`만 남은 줄도 포함).
    if (changedEnd - head != 1) return next
    val h = head
    if (!before[h].trimStart().startsWith("@")) return next
    // 바뀐 자리에 `@`로 시작하는 줄이 남아 있으면 키워드만 바꾼 것(또는 `@`만 남김)이다. 칸 줄은 둔다.
    val region = after.subList(head, (after.size - tail).coerceAtLeast(head))
    if (region.any { it.trimStart().startsWith("@") }) return next
    // 그 머리 줄 바로 아래 이어진 `#` 칸 줄을 모두 지운다.
    var end = h + 1
    while (end < before.size && before[end].trimStart().startsWith("#")) end++
    if (end == h + 1) return next
    val shift = after.size - before.size
    val drop = (h + 1 until end).map { it + shift }.toSet()
    return after.filterIndexed { index, _ -> index !in drop }.joinToString("\n")
}

/** 띄어쓰기 없는 `@조각` 줄(치는 중인 키워드). */
internal fun isAtFragment(line: String): Boolean =
    line.startsWith("@") && line.none { it.isWhitespace() || it == ':' }

/** 마지막 줄이 치는 중인 `@조각`(띄어쓰기 없음)이면 지운다. */
internal fun dropTypingAt(body: String): String {
    val lines = body.split('\n')
    if (!isAtFragment(lines.last())) return body
    return lines.dropLast(1).joinToString("\n").trimEnd()
}

internal fun consumeLinkLines(state: ComposerState, body: String): ReduceResult {
    val links = Grammar.parse(body)
        .filterIsInstance<Segment.Block>()
        .flatMap { it.links }
    if (links.isEmpty()) return ok(state.copy(body = body))
    val effects = mutableListOf<ComposerEffect>()
    for (link in links) {
        val already = state.frames.any {
            (it is DraftFrame.LinkedBlock && it.keyword == link.keyword && it.title == link.title) ||
                (it is DraftFrame.PublishedBlock && it.keyword == link.keyword && it.title == link.title)
        }
        if (!already) effects += ComposerEffect.LookupBlock(link.keyword, link.title)
    }
    val drop = links.mapTo(HashSet()) { it.line }
    val rest = body.split('\n').filterIndexed { index, _ -> index !in drop }.joinToString("\n")
    return ReduceResult(state.copy(body = rest), effects)
}

internal fun firstClosed(body: String): Segment.Block? =
    Grammar.parse(body).filterIsInstance<Segment.Block>().firstOrNull { it.close != Close.Open }

internal fun firstOpen(body: String): Segment.Block? =
    Grammar.parse(body).filterIsInstance<Segment.Block>().firstOrNull { it.close == Close.Open }
        ?: Grammar.parse(body).filterIsInstance<Segment.Block>().firstOrNull()

internal fun remainingAfter(body: String, block: Segment.Block): String {
    val lines = body.split('\n')
    val before = lines.subList(0, block.startLine).dropLastWhile { it.isBlank() }
    val after = if (block.endLine < lines.size) {
        lines.subList(block.endLine, lines.size).dropWhile { it.isBlank() }
    } else {
        emptyList()
    }
    return (before + after).joinToString("\n").trim()
}

internal fun absorbTemplate(
    templates: List<Template>,
    keyword: String,
    fields: List<RawField>,
): List<Template> {
    val existing = templates.find { it.keyword == keyword }
    val known = existing?.fields?.associateBy { it.key }.orEmpty()
    val added = fields.mapNotNull { raw ->
        if (raw.key.isBlank()) return@mapNotNull null
        val key = raw.key.trim()
        if (known.containsKey(key)) return@mapNotNull null
        val type = com.arch.sns.core.domain.model.FieldType.parse(raw.typeLabel.orEmpty())
            ?: com.arch.sns.core.domain.model.FieldType.Text
        TemplateField(key, type, tableKeysFor(type, raw.raw))
    }
    // 이미 있는 테이블 칸은 가장 최근 블록의 표 키로 바꾼다.
    val latestTableKeys = fields.mapNotNull { raw ->
        val key = raw.key.trim()
        val old = known[key] ?: return@mapNotNull null
        val keys = tableKeysFor(old.type, raw.raw)
        if (keys.isEmpty() || keys == old.tableKeys) null else key to keys
    }.toMap()
    if (existing == null) {
        return templates + Template(
            ownerId = UserId(""),
            keyword = keyword,
            fields = fields.mapNotNull { raw ->
                if (raw.key.isBlank()) null
                else {
                    val type = com.arch.sns.core.domain.model.FieldType.parse(raw.typeLabel.orEmpty())
                        ?: com.arch.sns.core.domain.model.FieldType.Text
                    TemplateField(raw.key.trim(), type, tableKeysFor(type, raw.raw))
                }
            },
        )
    }
    if (added.isEmpty() && latestTableKeys.isEmpty()) return templates
    return templates.map { template ->
        if (template.keyword != keyword) return@map template
        val updated = template.fields.map { field ->
            latestTableKeys[field.key]?.let { field.copy(tableKeys = it) } ?: field
        }
        template.copy(fields = updated + added)
    }
}

internal fun tableKeysFor(type: com.arch.sns.core.domain.model.FieldType, raw: String): List<String> =
    if (type is com.arch.sns.core.domain.model.FieldType.Table) Grammar.tableKeysOf(raw) else emptyList()

internal fun applyTemplateLines(body: String, keyword: String, fields: List<TemplateField>): String {
    if (fields.isEmpty()) return body
    val lines = body.split('\n').toMutableList()
    val index = lines.indexOfLast { line ->
        val s = line.trim()
        s.startsWith("@$keyword") && (
            s.length == keyword.length + 1 ||
                s.getOrNull(keyword.length + 1)?.isWhitespace() == true ||
                s.getOrNull(keyword.length + 1) == ':'
            )
    }
    if (index < 0) return body
    lines.addAll(index + 1, Grammar.templateLines(fields))
    return lines.joinToString("\n")
}
