package com.arch.sns.core.domain.composer

import com.arch.sns.core.domain.grammar.Grammar
import com.arch.sns.core.domain.rules.Limits
import com.arch.sns.core.domain.rules.RawField

/** 더한 장은 늘 장 줄 맨 뒤에 붙는다. */
internal fun insertFrame(state: ComposerState, frame: DraftFrame): ComposerState {
    if (state.frames.any { it.id == frame.id }) return state
    if ((frame is DraftFrame.PublishedBlock || frame is DraftFrame.LinkedBlock) &&
        state.blockCount >= Limits.BLOCKS_PER_POST
    ) {
        return state
    }
    return state.copy(frames = state.frames + frame)
}

internal fun moveFrameTo(state: ComposerState, from: Int, to: Int): ComposerState {
    if (from !in state.frames.indices || to !in state.frames.indices || from == to) return state
    val next = state.frames.toMutableList()
    val item = next.removeAt(from)
    next.add(to, item)
    val current = state.current?.let { cur ->
        when {
            cur == from -> to
            from < to && cur in (from + 1)..to -> cur - 1
            from > to && cur in to until from -> cur + 1
            else -> cur
        }
    }
    return state.copy(frames = next, current = current)
}

internal fun moveFrameBy(state: ComposerState, delta: Int): ComposerState {
    val from = state.current ?: return state
    return moveFrameTo(state, from, from + delta)
}

internal fun removeFrame(state: ComposerState): ComposerState {
    if (state.frames.isEmpty()) return state
    val index = (state.current ?: 0).coerceIn(state.frames.indices)
    return removeFrameAt(state, index)
}

internal fun removeFrameAt(state: ComposerState, index: Int): ComposerState {
    if (state.frames.isEmpty() || index !in state.frames.indices) return state
    val removed = state.frames[index]
    val frames = state.frames.toMutableList().also { it.removeAt(index) }
    var editing = state.editing
    var editingFrameId = state.editingFrameId
    val forking = state.forkSource?.frameId == removed.id
    if ((removed is DraftFrame.PublishedBlock || forking) && editingFrameId == removed.id) {
        // 펼쳐 둔 채 장을 빼면 펼친 문장도 버린다(복사해 고치던 남의 블록 장도 같음).
        editing = null
        editingFrameId = null
    }
    val current = when {
        state.current == null -> null
        frames.isEmpty() -> null
        else -> state.current.let { cur ->
            when {
                cur > index -> cur - 1
                cur >= frames.size -> frames.lastIndex
                else -> cur
            }
        }
    }
    return state.copy(
        frames = frames,
        current = current,
        editing = editing,
        editingFrameId = editingFrameId,
        forkSource = if (forking) null else state.forkSource,
    )
}

internal fun reopen(state: ComposerState, frameId: String): ComposerState {
    val frame = state.frames.filterIsInstance<DraftFrame.PublishedBlock>().find { it.id == frameId }
        ?: return state
    return openFrameForEdit(state.copy(forkSource = null), frameId, EditingBlock(frame.keyword, frame.title, frame.fields))
}

/**
 * 남의 블록 장을 복사해 고친다(2026-11-05). 원작은 그대로 두고, 닫으면 같은 자리에 새 내 블록 장이 들어선다.
 * 되돌리면 원작 링크 장으로 돌아간다.
 */
internal fun fork(state: ComposerState, frameId: String, fields: List<RawField>): ComposerState {
    val frame = state.frames.filterIsInstance<DraftFrame.LinkedBlock>().find { it.id == frameId }
        ?: return state
    val live = EditingBlock(frame.keyword, frame.title, fields.ifEmpty { frame.fields })
    return openFrameForEdit(state.copy(forkSource = ForkSource(frameId, frame.blockId)), frameId, live)
}

internal fun openFrameForEdit(state: ComposerState, frameId: String, live: EditingBlock): ComposerState {
    return if (state.mode == WritingMode.Block) {
        val current = state.editing
        val body = if (current != null) {
            val grammar = Grammar.render(current.keyword, current.title, current.fields)
            if (state.body.isBlank()) grammar else state.body.trimEnd() + "\n" + grammar
        } else {
            state.body
        }
        state.copy(
            editing = live,
            body = body,
            editingFrameId = frameId,
            current = null,
        )
    } else {
        val grammar = Grammar.render(live.keyword, live.title, live.fields)
        val body = if (state.body.isBlank()) grammar else state.body.trimEnd() + "\n" + grammar
        state.copy(
            body = body,
            editingFrameId = frameId,
            editing = null,
            current = null,
        )
    }
}

