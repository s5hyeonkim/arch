package com.arch.sns.core.domain.composer

import com.arch.sns.core.domain.model.Visibility
import com.arch.sns.core.domain.rules.BlockProblem
import com.arch.sns.core.domain.rules.Limits
import com.arch.sns.core.domain.rules.takeCodePoints

object Composer {
    const val PUBLISH_UNDO_MS = 3_000L

    fun reduce(state: ComposerState, event: ComposerEvent): ReduceResult {
        if (state.locked &&
            event !is ComposerEvent.EditBody &&
            event !is ComposerEvent.SetTitle &&
            event !is ComposerEvent.PickPlace &&
            event !is ComposerEvent.PickBlockRef &&
            event !is ComposerEvent.SetPhotoCaption &&
            event !is ComposerEvent.NoticeElapsed &&
            event !is ComposerEvent.UndoNotice &&
            event !is ComposerEvent.ConfirmPublishBlock &&
            event !is ComposerEvent.UndoPublishBlock
        ) {
            return ReduceResult(state)
        }
        return when (event) {
            is ComposerEvent.Start -> ReduceResult(event.seed.copy(source = event.source))
            is ComposerEvent.SetTitle -> ok(
                state.copy(title = event.value.takeCodePoints(Limits.POST_TITLE), postProblems = emptyList()),
            )
            is ComposerEvent.EditBody ->
                if (state.locked) {
                    // 안내 중에는 글자만 받는다. 줄 규칙은 안내가 끝난 뒤 다음 입력에서 본다.
                    ok(state.copy(body = event.value.takeCodePoints(Limits.POST_BODY)))
                } else {
                    editBody(state, event.value)
                }
            is ComposerEvent.SetMode -> ok(setMode(state, event.mode))
            is ComposerEvent.UpdateField -> ok(updateField(state, event.index, event.raw))
            is ComposerEvent.AddField -> ok(addField(state, event.key, event.typeLabel, event.raw))
            is ComposerEvent.RemoveField -> ok(removeField(state, event.index))
            is ComposerEvent.SetBlockTitle -> {
                val editing = state.editing ?: return ReduceResult(state)
                // 타이틀을 고치면 타이틀 표시(없음·같은 이름·너무 김)는 지운다. 다시 닫을 때 다시 본다.
                ok(
                    state.copy(
                        editing = editing.copy(title = event.title.takeCodePoints(Limits.BLOCK_TITLE)),
                        problems = state.problems.filterNot {
                            it is BlockProblem.TitleMissing || it is BlockProblem.TitleTaken || it is BlockProblem.TitleTooLong
                        },
                    ),
                )
            }
            is ComposerEvent.AddPhoto -> addPhoto(state, event.id, event.storagePath)
            is ComposerEvent.PhotoReady -> onPhotoReady(state, event.localId, event.storagePath)
            is ComposerEvent.PhotoFailed -> ok(markPhotoFailed(state, event.localId))
            is ComposerEvent.RetryPhoto -> retryPhoto(state, event.localId)
            is ComposerEvent.StartNewBlock, is ComposerEvent.AddBlockFromTemplate -> {
                when (event) {
                    is ComposerEvent.StartNewBlock -> startNewBlock(state, event.id, event.keyword, event.atLine)
                    is ComposerEvent.AddBlockFromTemplate -> startNewBlock(state, event.id, event.keyword, null)
                }
            }
            is ComposerEvent.LinkInsteadOfNew -> ok(linkInsteadOfNew(state, event))
            ComposerEvent.OpenBlankBlock -> ok(openBlankBlock(state))
            is ComposerEvent.SetBlockKeyword -> setBlockKeyword(state, event.keyword)
            ComposerEvent.DiscardOpenBlock -> ok(discardOpenBlock(state))
            is ComposerEvent.AddLinkedBlock -> ok(
                insertFrame(
                    state,
                    DraftFrame.LinkedBlock(event.id, event.keyword, event.title, event.fields, event.blockId),
                ),
            )
            is ComposerEvent.AddExistingBlock -> ok(
                insertFrame(
                    state,
                    DraftFrame.LinkedBlock(event.id, event.keyword, event.title, event.fields, blockId = event.id),
                ),
            )
            is ComposerEvent.OpenFrameDetail, is ComposerEvent.SelectFrame -> {
                val index = when (event) {
                    is ComposerEvent.OpenFrameDetail -> event.index
                    is ComposerEvent.SelectFrame -> event.index
                }
                ok(state.copy(current = index.coerceIn(0, (state.frames.size - 1).coerceAtLeast(0))))
            }
            ComposerEvent.CloseFrameDetail -> ok(state.copy(current = null))
            is ComposerEvent.MoveFrame -> ok(moveFrameTo(state, event.from, event.to))
            is ComposerEvent.MoveFrameBy -> ok(moveFrameBy(state, event.delta))
            ComposerEvent.RemoveCurrentFrame, ComposerEvent.RemoveFrame -> ok(removeFrame(state))
            is ComposerEvent.RemoveFrameAt -> ok(removeFrameAt(state, event.index))
            is ComposerEvent.ReopenPublished, is ComposerEvent.OpenPublishedLink -> {
                val id = when (event) {
                    is ComposerEvent.ReopenPublished -> event.frameId
                    is ComposerEvent.OpenPublishedLink -> event.frameId
                }
                ok(reopen(state, id))
            }
            is ComposerEvent.ForkLinked -> ok(fork(state, event.frameId, event.fields))
            ComposerEvent.CloseEditingBlock, ComposerEvent.RequestCloseBlock -> closeEditing(state)
            ComposerEvent.NoticeElapsed, ComposerEvent.ConfirmPublishBlock -> settleNotice(state)
            ComposerEvent.UndoNotice, ComposerEvent.UndoPublishBlock -> undoNotice(state)
            is ComposerEvent.ProvideTitle -> provideTitle(state, event.title)
            ComposerEvent.ResolveDuplicateLink -> resolveDuplicateLink(state)
            ComposerEvent.ResolveDuplicateRename -> resolveDuplicateRename(state)
            is ComposerEvent.ResolveDuplicateRecord -> resolveDuplicateRecord(state, event)
            is ComposerEvent.SyncOwnedBlocks -> ok(state.copy(ownedBlocks = event.blocks))
            is ComposerEvent.PickPlace -> ok(state.copy(places = state.places + (event.place.name to event.place)))
            is ComposerEvent.PickBlockRef -> ok(state.copy(blockRefs = state.blockRefs + (event.ref.label to event.ref)))
            is ComposerEvent.SetPhotoCaption -> ok(
                state.copy(
                    frames = state.frames.map { frame ->
                        if (frame is DraftFrame.Photo && frame.id == event.frameId) {
                            frame.copy(caption = event.caption.replace('\n', ' ').takeCodePoints(Limits.PHOTO_CAPTION))
                        } else {
                            frame
                        }
                    },
                ),
            )
            is ComposerEvent.SaveTemplate -> saveTemplate(state, event.keyword, event.fields)
            ComposerEvent.DismissTemplateSheet, ComposerEvent.DismissUnseen -> ok(state)
            ComposerEvent.ToggleVisibility -> ok(
                state.copy(
                    visibility = if (state.visibility == Visibility.Public) Visibility.Private else Visibility.Public,
                ),
            )
            ComposerEvent.PublishPost -> publishPost(state)
            ComposerEvent.PublishSucceeded -> ok(state.copy(publishing = false))
            is ComposerEvent.PublishFailed -> ok(state.copy(publishing = false))
        }
    }
}

/** 화면·브릿지 호환 별칭 */
typealias LiveBlock = EditingBlock
