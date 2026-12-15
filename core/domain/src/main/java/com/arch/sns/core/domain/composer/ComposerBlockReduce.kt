package com.arch.sns.core.domain.composer

import com.arch.sns.core.domain.grammar.Close
import com.arch.sns.core.domain.grammar.Grammar
import com.arch.sns.core.domain.grammar.Segment
import com.arch.sns.core.domain.rules.BlockProblem
import com.arch.sns.core.domain.rules.Limits
import com.arch.sns.core.domain.rules.RawField
import com.arch.sns.core.domain.rules.takeCodePoints

internal fun startNewBlock(state: ComposerState, id: String, keyword: String, atLine: Int?): ReduceResult {
    if (com.arch.sns.core.domain.rules.Names.check(keyword) != null) return ReduceResult(state)
    val lines = state.body.split('\n')
    val fragment = atLine?.takeIf { it in lines.indices && isAtFragment(lines[it]) }
        ?: lines.lastIndex.takeIf { isAtFragment(lines.last()) }
    val without = if (fragment == null) lines else lines.filterIndexed { i, _ -> i != fragment }
    if (state.editing != null || openBlockOf(without.joinToString("\n")) != null) return ReduceResult(state)
    val template = state.templates.find { it.keyword == keyword }
    val next = if (state.mode == WritingMode.Block) {
        val fields = template?.fields?.map { RawField(it.key, it.type.label, it.startRaw) }.orEmpty()
        state.copy(
            body = without.joinToString("\n").trimEnd(),
            editing = EditingBlock(keyword, title = "", fields = fields),
            editingFrameId = null,
            current = null,
        )
    } else {
        // 인라인: `@키워드 ` 줄과 양식 줄을 바로 넣는다. 모바일은 엔터를 거의 안 쓰므로 타이틀 뒤 엔터를 기다리지 않는다.
        val head = listOf("@$keyword ") + template?.let { Grammar.templateLines(it.fields) }.orEmpty()
        val body = if (fragment != null) {
            lines.subList(0, fragment) + head + lines.subList(fragment + 1, lines.size)
        } else {
            val base = state.body.trimEnd()
            (if (base.isEmpty()) emptyList() else listOf(base)) + head
        }
        state.copy(body = body.joinToString("\n"), editingFrameId = null, current = null)
    }
    // 양식이 없으면 빈 카드(또는 `@키워드 ` 줄만)로 연다. 칸은 직접 더한다.
    return ok(next)
}

/**
 * 인라인에서 열린 블록의 머리 줄에서 **`@`까지 지우면** 그 블록의 `#` 칸 줄을 모두 지운다(2026-11-05).
 * 키워드만 바꾸면(`@시음` → `@요리`) 칸 줄은 그대로 둔다. 다른 키워드로 블록을 복사하는 데 쓴다.
 * 머리 줄만 바뀐 편집(그 아래 줄은 그대로)일 때만 본다.
 */
internal fun openBlankBlock(state: ComposerState): ComposerState {
    if (state.editing != null || openBlockOf(dropTypingAt(state.body)) != null) return state
    if (state.mode == WritingMode.Inline) {
        val base = dropTypingAt(state.body).trimEnd()
        return state.copy(
            body = if (base.isEmpty()) "@" else "$base\n@",
            editingFrameId = null,
            current = null,
            problems = emptyList(),
        )
    }
    return state.copy(
        editing = EditingBlock(keyword = "", title = "", fields = emptyList()),
        editingFrameId = null,
        current = null,
        problems = emptyList(),
    )
}

internal fun setBlockKeyword(state: ComposerState, raw: String): ReduceResult {
    val editing = state.editing ?: return ReduceResult(state)
    val keyword = raw.trim().removePrefix("@").trim().takeCodePoints(Limits.NAME)
    if (keyword.isEmpty()) return ReduceResult(state)
    // 키워드 규칙(글자로 시작, 띄어쓰기·기호 없음)에 맞지 않으면 정하지 않고 키워드 칸을 표시한다.
    com.arch.sns.core.domain.rules.Names.check(keyword)?.let { error ->
        return ok(state.copy(problems = listOf(BlockProblem.Keyword(error))))
    }
    val template = state.templates.find { it.keyword == keyword }
    val fields = if (editing.fields.isEmpty()) {
        template?.fields?.map { RawField(it.key, it.type.label, it.startRaw) }.orEmpty()
    } else {
        editing.fields
    }
    return ok(state.copy(editing = editing.copy(keyword = keyword, fields = fields), problems = emptyList()))
}

internal fun discardOpenBlock(state: ComposerState): ComposerState {
    if (state.editing != null) {
        return state.copy(editing = null, editingFrameId = null, problems = emptyList())
    }
    val open = openBlockOf(state.body) ?: return state.copy(editingFrameId = null)
    val lines = state.body.split('\n')
    val kept = lines.subList(0, open.startLine) + lines.subList(open.endLine.coerceAtMost(lines.size), lines.size)
    return state.copy(
        body = kept.joinToString("\n").trimEnd(),
        editingFrameId = null,
        problems = emptyList(),
    )
}

internal fun openBlockOf(body: String): Segment.Block? =
    Grammar.parse(body).filterIsInstance<Segment.Block>().firstOrNull { it.close == Close.Open }

/** 타이틀 후보에서 기존 블록을 고름. 열던 새 블록(다시 펼친 블록은 아님)을 버리고 링크를 맨 뒤에 붙인다. */
internal fun linkInsteadOfNew(state: ComposerState, event: ComposerEvent.LinkInsteadOfNew): ComposerState {
    var next = state
    if (state.editingFrameId == null) {
        if (state.mode == WritingMode.Block && state.editing != null) {
            next = next.copy(editing = null)
        } else {
            val open = openBlockOf(state.body)
            if (open != null && open.keyword == event.keyword) {
                val lines = state.body.split('\n')
                val kept = lines.subList(0, open.startLine) + lines.subList(open.endLine.coerceAtMost(lines.size), lines.size)
                next = next.copy(body = kept.joinToString("\n").trimEnd())
            }
        }
    }
    return insertFrame(
        next.copy(problems = emptyList()),
        DraftFrame.LinkedBlock(
            id = "link-${event.blockId}",
            keyword = event.keyword,
            title = event.title,
            fields = event.fields,
            blockId = event.blockId,
        ),
    )
}
