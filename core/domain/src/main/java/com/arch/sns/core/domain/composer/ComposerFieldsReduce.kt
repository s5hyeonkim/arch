package com.arch.sns.core.domain.composer

import com.arch.sns.core.domain.grammar.Grammar
import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.domain.rules.Limits
import com.arch.sns.core.domain.rules.RawField

internal fun setMode(state: ComposerState, mode: WritingMode): ComposerState {
    if (mode == state.mode) return state
    return when (mode) {
        WritingMode.Inline -> {
            val editing = state.editing ?: return state.copy(mode = WritingMode.Inline)
            val grammar = Grammar.render(editing.keyword, editing.title, editing.fields)
            val body = if (state.body.isBlank()) grammar else state.body.trimEnd() + "\n" + grammar
            state.copy(mode = WritingMode.Inline, editing = null, body = body)
        }
        WritingMode.Block -> {
            val open = firstOpen(state.body) ?: firstClosed(state.body)
            if (open != null) {
                state.copy(
                    mode = WritingMode.Block,
                    editing = EditingBlock(open.keyword, open.title, open.fields),
                    body = remainingAfter(state.body, open),
                    pending = null,
                )
            } else {
                state.copy(mode = WritingMode.Block)
            }
        }
    }
}

internal fun updateField(state: ComposerState, index: Int, raw: String): ComposerState {
    val editing = state.editing ?: return state
    val fields = editing.fields.toMutableList()
    val field = fields.getOrNull(index) ?: return state
    fields[index] = field.copy(raw = raw)
    return state.copy(editing = editing.copy(fields = fields), problems = emptyList())
}

internal fun addField(state: ComposerState, key: String, typeLabel: String, raw: String): ComposerState {
    val editing = state.editing ?: return state
    if (state.mode != WritingMode.Block) return state
    if (editing.fields.size >= Limits.KEYS_PER_BLOCK) return state
    val trimmed = key.trim()
    if (trimmed.isEmpty()) return state
    if (editing.fields.any { it.key == trimmed }) return state
    val label = typeLabel.ifBlank { FieldType.Text.label }
    return state.copy(
        editing = editing.copy(fields = editing.fields + RawField(trimmed, label, raw)),
        problems = emptyList(),
    )
}

internal fun removeField(state: ComposerState, index: Int): ComposerState {
    val editing = state.editing ?: return state
    if (state.mode != WritingMode.Block) return state
    if (index !in editing.fields.indices) return state
    val fields = editing.fields.toMutableList().also { it.removeAt(index) }
    return state.copy(editing = editing.copy(fields = fields), problems = emptyList())
}

