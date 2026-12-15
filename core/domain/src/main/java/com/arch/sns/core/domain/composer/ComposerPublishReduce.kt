package com.arch.sns.core.domain.composer

import com.arch.sns.core.domain.grammar.Grammar
import com.arch.sns.core.domain.model.Template
import com.arch.sns.core.domain.model.TemplateField
import com.arch.sns.core.domain.model.UserId
import com.arch.sns.core.domain.rules.PostRules
import com.arch.sns.core.domain.rules.RawField

internal fun saveTemplate(
    state: ComposerState,
    keyword: String,
    fields: List<TemplateField>,
): ReduceResult {
    val templates = absorbTemplate(state.templates, keyword, fields.map { RawField(it.key, it.type.label, it.startRaw) })
        .map { if (it.keyword == keyword) it.copy(fields = fields) else it }
        .let { list ->
            if (list.any { it.keyword == keyword }) list
            else list + Template(ownerId = UserId(""), keyword = keyword, fields = fields)
        }
    val editing = state.editing
    if (state.mode == WritingMode.Block && editing != null && editing.keyword == keyword && editing.fields.isEmpty()) {
        return ok(
            state.copy(
                templates = templates,
                editing = editing.copy(fields = fields.map { RawField(it.key, it.type.label, it.startRaw) }),
            ),
        )
    }
    val applied = applyTemplateLines(state.body, keyword, fields)
    var next = state.copy(templates = templates, body = applied)
    if (state.mode == WritingMode.Block && state.editing == null) {
        val open = firstOpen(applied)
        if (open != null && open.keyword == keyword) {
            next = next.copy(
                editing = EditingBlock(open.keyword, open.title, open.fields),
                body = remainingAfter(applied, open),
            )
        }
    }
    return ok(next)
}

/** 열린 블록을 닫아 확인하고, 글 규칙을 본다. 통과하면 효과 없는 상태로 돌려준다. */
internal fun commitOpenBlocks(state: ComposerState): ReduceResult {
    if (state.locked) return ReduceResult(state)
    var next = state
    val editing = next.editing
    if (next.mode == WritingMode.Block && editing != null) {
        val closed = closeEditing(next)
        if (closed.state.pending != null || closed.state.problems.isNotEmpty()) return closed
        next = closed.state
    }
    while (true) {
        val closed = firstClosed(next.body) ?: break
        val result = beginClose(
            next,
            EditingBlock(closed.keyword, closed.title, closed.fields),
            undoBody = next.body,
            remainingBody = remainingAfter(next.body, closed),
            frameId = next.editingFrameId,
        )
        if (result.state.pending is Pending.Notice) {
            val settled = settleNotice(result.state)
            if (settled.state.pending != null || settled.state.problems.isNotEmpty()) return settled
            next = settled.state
        } else {
            return result
        }
    }
    if (next.mode == WritingMode.Inline) {
        val open = openBlockOf(next.body)
        if (open != null) {
            val result = beginClose(
                next,
                EditingBlock(open.keyword, open.title, open.fields),
                undoBody = next.body,
                remainingBody = remainingAfter(next.body, open),
                frameId = next.editingFrameId,
            )
            if (result.state.pending !is Pending.Notice) return result
            val settled = settleNotice(result.state)
            if (settled.state.pending != null || settled.state.problems.isNotEmpty()) return settled
            next = settled.state
        }
    }
    val problems = PostRules.check(next.title, next.body, next.photoCount, next.blockCount)
    if (problems.isNotEmpty()) {
        return ok(next.copy(postProblems = problems))
    }
    return ok(next.copy(postProblems = emptyList()))
}

internal fun ReduceResult.canLeaveWriting(): Boolean =
    effects.isEmpty() &&
        state.pending == null &&
        state.problems.isEmpty() &&
        state.postProblems.isEmpty()

internal fun publishPost(state: ComposerState): ReduceResult {
    val prepared = commitOpenBlocks(state)
    if (!prepared.canLeaveWriting()) return prepared
    val next = prepared.state
    if (next.hasFailedPhoto) return ok(next.copy(publishing = false, awaitingUpload = false))
    if (next.photosUploading) return ok(next.copy(awaitingUpload = true, publishing = false))
    return ok(next.copy(awaitingUpload = false, publishing = true), ComposerEffect.Publish)
}
