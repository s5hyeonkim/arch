package com.arch.sns.core.domain.composer

import com.arch.sns.core.domain.grammar.Grammar
import com.arch.sns.core.domain.rules.BlockCheck
import com.arch.sns.core.domain.rules.BlockDraft
import com.arch.sns.core.domain.rules.BlockProblem
import com.arch.sns.core.domain.rules.BlockRules
import com.arch.sns.core.domain.rules.Limits
import com.arch.sns.core.domain.rules.takeCodePoints

internal fun beginClose(
    state: ComposerState,
    block: EditingBlock,
    undoBody: String,
    remainingBody: String,
    frameId: String?,
): ReduceResult {
    val template = state.templates.find { it.keyword == block.keyword }?.fields.orEmpty()
    when (val check = BlockRules.check(BlockDraft(block.keyword, block.title, block.fields), template)) {
        is BlockCheck.Invalid -> {
            // 값이 틀리거나 타이틀이 비면 묻지 않고, 문법을 본문에 남기고(블록 모드면 카드를 연 채로) 그 자리를 표시한다.
            // 블록 모드는 카드에 두므로 본문에는 문법을 되돌리지 않는다(되돌리면 블록이 두 번 보인다).
            val blockMode = state.mode == WritingMode.Block
            return ok(
                state.copy(
                    body = if (blockMode) remainingBody else undoBody,
                    editing = if (blockMode) block else null,
                    pending = null,
                    problems = check.problems,
                ),
            )
        }
        is BlockCheck.Ok -> {
            val normalized = block.copy(keyword = check.keyword, title = check.title)
            // 같은 기록(분류·타이틀·상위가 같음)이 있을 때만 묻는다. 이름만 같고 상위가 다르면 묻지 않고
            // 새 기록으로 만들되, 서버의 이름 겹침 검사는 넘도록 asRecord로 보낸다(2026-11-16).
            val sameName = sameNameBlocks(state, normalized.keyword, normalized.title, frameId)
            val parentId = draftParentId(state, normalized)
            val clash = sameName.firstOrNull { it.parentId == parentId }
            if (clash != null) {
                return ok(
                    state.copy(
                        body = remainingBody,
                        editing = null,
                        pending = Pending.DuplicateName(
                            normalized,
                            undoBody,
                            remainingBody,
                            frameId,
                            existingId = clash.id,
                        ),
                        problems = emptyList(),
                    ),
                    ComposerEffect.AskDuplicateName(normalized.keyword, normalized.title, clash.id),
                )
            }
            return placeWithNotice(state, normalized, undoBody, remainingBody, frameId, asRecord = sameName.isNotEmpty())
        }
    }
}

/** 만드는 블록의 상위 칸이 가리키는 기록 id. 상위 칸이 없거나 후보에서 고르지 않았으면 null. */
internal fun draftParentId(state: ComposerState, block: EditingBlock): String? {
    val template = state.templates.find { it.keyword == block.keyword }?.fields.orEmpty()
    val field = block.fields.firstOrNull { f ->
        val type = f.typeLabel?.let { com.arch.sns.core.domain.model.FieldType.parse(it) } ?: template.find { it.key == f.key }?.type
        type == com.arch.sns.core.domain.model.FieldType.Parent
    } ?: return null
    return state.blockRefs[field.raw.trim()]?.blockId
}

/** 같은 분류·타이틀(띄어쓰기·대소문자 무시)의 내 블록들. 지금 다시 펼친 그 장은 뺀다. 상위는 보지 않는다. */
internal fun sameNameBlocks(
    state: ComposerState,
    keyword: String,
    title: String,
    frameId: String?,
): List<OwnedBlock> {
    val selfIds = buildSet {
        frameId?.let { add(it) }
        state.frames.find { it.id == frameId }?.let { frame ->
            when (frame) {
                is DraftFrame.PublishedBlock -> frame.serverBlockId?.let { add(it) }
                is DraftFrame.LinkedBlock -> add(frame.blockId)
                else -> Unit
            }
        }
    }
    val norm = com.arch.sns.core.domain.graph.ConnectionGraph.normalize(title)
    return state.ownedBlocks.filter { owned ->
        owned.keyword == keyword && com.arch.sns.core.domain.graph.ConnectionGraph.normalize(owned.title) == norm && owned.id !in selfIds
    }
}

internal fun closeEditing(state: ComposerState): ReduceResult {
    val editing = state.editing ?: return ReduceResult(state)
    if (state.mode != WritingMode.Block) return ReduceResult(state)
    if (editing.keyword.isBlank()) {
        // 블록 버튼으로 연 카드에 키워드를 아직 안 정함. 묻지 않고 키워드 칸을 표시한다.
        val check = BlockRules.check(BlockDraft(editing.keyword, editing.title, editing.fields), emptyList())
        val problems = (check as? BlockCheck.Invalid)?.problems.orEmpty().filterIsInstance<BlockProblem.Keyword>()
        return ok(state.copy(problems = problems))
    }
    val grammar = Grammar.render(editing.keyword, editing.title, editing.fields)
    val undoBody = if (state.body.isBlank()) grammar else state.body.trimEnd() + "\n" + grammar
    return beginClose(
        state,
        editing,
        undoBody = undoBody,
        remainingBody = state.body,
        frameId = state.editingFrameId,
    )
}

internal fun settleNotice(state: ComposerState): ReduceResult {
    val notice = state.pending as? Pending.Notice ?: return ReduceResult(state)
    // 장은 안내를 띄울 때 이미 들어가 있다. 흐림만 풀고 확정한다. 본문은 안내 중 이어 쓴 그대로.
    return ok(
        state.copy(
            forkSource = null,
            // 안내는 한 번에 하나뿐이므로 흐린 장을 모두 푼다(장 id가 바뀌었어도 남지 않게).
            frames = state.frames.map {
                if (it is DraftFrame.PublishedBlock && it.pending) it.copy(pending = false) else it
            },
            pending = null,
        ),
    )
}

internal fun undoNotice(raw: ComposerState): ReduceResult {
    val notice = raw.pending as? Pending.Notice ?: return ReduceResult(raw)
    // 바로 넣었던 장을 뺀다. 고치기였으면 고치기 전 장으로 돌려놓는다.
    val state = raw.copy(
        frames = raw.frames.mapNotNull {
            if (it.id != notice.placedFrameId) it else notice.previousFrame
        },
        templates = notice.previousTemplates,
    )
    if (state.mode == WritingMode.Block) {
        // 블록 모드: 카드를 다시 열고, 본문은 지금 것(안내 중 이어 쓴 글 포함) 그대로.
        return ok(
            state.copy(
                editing = notice.block,
                pending = null,
                editingFrameId = notice.frameId,
            ),
        )
    }
    // 인라인: 문법을 원래 자리에 돌려놓고, 안내 중 끝에 이어 쓴 글은 그 뒤에 붙인다.
    val body = when {
        state.body == notice.bodyAtNotice -> notice.undoBody
        state.body.startsWith(notice.bodyAtNotice) -> {
            val typed = state.body.substring(notice.bodyAtNotice.length)
            if (notice.undoBody.endsWith("\n") && typed.startsWith("\n")) {
                notice.undoBody + typed.drop(1)
            } else {
                notice.undoBody + typed
            }
        }
        else -> {
            // 중간을 고쳤으면 글은 그대로 두고 문법을 끝에 다시 펼친다.
            val grammar = Grammar.render(notice.block.keyword, notice.block.title, notice.block.fields)
            if (state.body.isBlank()) grammar else state.body.trimEnd() + "\n" + grammar
        }
    }
    return ok(
        state.copy(
            body = body,
            editing = null,
            pending = null,
            editingFrameId = notice.frameId,
        ),
    )
}

internal fun provideTitle(state: ComposerState, title: String): ReduceResult {
    val need = state.pending as? Pending.NeedTitle ?: return ReduceResult(state)
    val trimmed = title.trim().takeCodePoints(Limits.BLOCK_TITLE)
    if (trimmed.isEmpty()) return ReduceResult(state)
    val block = need.block.copy(title = trimmed)
    return beginClose(state, block, need.undoBody, need.remainingBody, need.frameId)
}

/** 블록을 장 줄에 바로 넣고(흐리게) 발행 안내를 띄운다. 안내가 끝나면 확정, 되돌리면 뺀다. */
internal fun placeWithNotice(
    state: ComposerState,
    normalized: EditingBlock,
    undoBody: String,
    remainingBody: String,
    frameId: String?,
    asRecord: Boolean = false,
): ReduceResult {
    // 3초를 기다리지 않고 장 줄에 바로 넣는다(흐리게). 안내가 끝나면 확정, 되돌리면 뺀다.
    val previousIndex = frameId?.let { id -> state.frames.indexOfFirst { it.id == id } } ?: -1
    val previous = state.frames.getOrNull(previousIndex)
        ?.takeIf { it is DraftFrame.PublishedBlock || (it is DraftFrame.LinkedBlock && state.forkSource?.frameId == frameId) }
    val placed = placeBlock(state, normalized, remainingBody, frameId).state
    // 고치기면 같은 자리(복사해 고치기는 새 id), 새 블록이면 맨 뒤
    val placedId = if (previous != null) placed.frames.getOrNull(previousIndex)?.id else placed.frames.lastOrNull()?.id
    return ok(
        placed.copy(
            frames = placed.frames.map {
                if (it.id == placedId && it is DraftFrame.PublishedBlock) it.copy(pending = true, asRecord = asRecord || it.asRecord) else it
            },
            pending = Pending.Notice(
                normalized,
                undoBody,
                frameId,
                bodyAtNotice = remainingBody,
                placedFrameId = placedId,
                previousFrame = previous,
                previousTemplates = state.templates,
            ),
        ),
        ComposerEffect.ShowPublishNotice,
    )
}

internal fun resolveDuplicateRecord(state: ComposerState, event: ComposerEvent.ResolveDuplicateRecord): ReduceResult {
    val dup = state.pending as? Pending.DuplicateName
    if (dup != null) {
        return placeWithNotice(state.copy(pending = null), dup.block, dup.undoBody, dup.remainingBody, dup.frameId, asRecord = true)
    }
    val keyword = event.keyword ?: return ReduceResult(state)
    val title = event.title ?: return ReduceResult(state)
    return ok(
        state.copy(
            frames = state.frames.map {
                if (it is DraftFrame.PublishedBlock && it.keyword == keyword && it.title == title) it.copy(asRecord = true) else it
            },
        ),
    )
}

internal fun resolveDuplicateLink(state: ComposerState): ReduceResult {
    val dup = state.pending as? Pending.DuplicateName ?: return ReduceResult(state)
    val linked = DraftFrame.LinkedBlock(
        id = dup.existingId,
        keyword = dup.block.keyword,
        title = dup.block.title,
        fields = dup.block.fields,
        blockId = dup.existingId,
    )
    val withoutSelf = if (dup.frameId != null) {
        state.copy(frames = state.frames.filterNot { it.id == dup.frameId })
    } else {
        state
    }
    val inserted = insertFrame(withoutSelf, linked)
    return ok(
        inserted.copy(
            body = dup.remainingBody,
            editing = null,
            editingFrameId = null,
            pending = null,
            problems = emptyList(),
        ),
    )
}

internal fun resolveDuplicateRename(state: ComposerState): ReduceResult {
    val dup = state.pending as? Pending.DuplicateName ?: return ReduceResult(state)
    return ok(
        state.copy(
            body = if (state.mode == WritingMode.Block) dup.remainingBody else dup.undoBody,
            editing = if (state.mode == WritingMode.Block) dup.block else null,
            editingFrameId = dup.frameId,
            pending = null,
            problems = listOf(BlockProblem.TitleTaken),
        ),
    )
}

internal fun placeBlock(
    state: ComposerState,
    block: EditingBlock,
    remainingBody: String,
    editingFrameId: String?,
): ReduceResult {
    val index = editingFrameId?.let { id -> state.frames.indexOfFirst { it.id == id } } ?: -1
    val frames: List<DraftFrame>
    val selected: Int?
    val fork = state.forkSource?.takeIf { it.frameId == editingFrameId }
    if (index >= 0 && state.frames[index] is DraftFrame.PublishedBlock) {
        val before = state.frames[index] as DraftFrame.PublishedBlock
        frames = state.frames.toMutableList().also {
            it[index] = DraftFrame.PublishedBlock(
                id = editingFrameId!!,
                keyword = block.keyword,
                title = block.title,
                fields = block.fields.filter { f -> f.key.isNotBlank() },
                forkOf = before.forkOf,
            )
        }
        selected = index
    } else if (index >= 0 && fork != null && state.frames[index] is DraftFrame.LinkedBlock) {
        // 복사해 고치기: 원작 링크 장 자리에 새 내 블록 장(새 id, 원작 표시).
        val id = "blk_" + java.util.UUID.randomUUID().toString().replace("-", "")
        frames = state.frames.toMutableList().also {
            it[index] = DraftFrame.PublishedBlock(
                id = id,
                keyword = block.keyword,
                title = block.title,
                fields = block.fields.filter { f -> f.key.isNotBlank() },
                forkOf = fork.blockId,
            )
        }
        selected = index
    } else {
        // 블록 id는 앱이 미리 만들고 서버도 그대로 쓴다(api.md). 글마다·블록마다 고유해야 한다.
        // 예전에는 "block-키워드-장순서"라서 다른 글의 같은 키워드 첫 블록과 id가 겹쳐,
        // 서버가 앞 글의 블록을 다시 발행한 것으로 보고 덮어썼다(아카이브 번호도 안 올라감).
        val id = "blk_" + java.util.UUID.randomUUID().toString().replace("-", "")
        val frame = DraftFrame.PublishedBlock(
            id = id,
            keyword = block.keyword,
            title = block.title,
            fields = block.fields.filter { it.key.isNotBlank() },
        )
        frames = state.frames + frame
        selected = frames.lastIndex
    }
    val absorbed = absorbTemplate(state.templates, block.keyword, block.fields)
    return ok(
        state.copy(
            body = remainingBody,
            frames = frames,
            current = selected.takeIf { state.current != null },
            editing = null,
            editingFrameId = null,
            pending = null,
            templates = absorbed,
            problems = emptyList(),
            ),
    )
}

