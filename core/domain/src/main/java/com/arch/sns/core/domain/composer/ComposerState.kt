package com.arch.sns.core.domain.composer

import com.arch.sns.core.domain.grammar.Close
import com.arch.sns.core.domain.grammar.Grammar
import com.arch.sns.core.domain.grammar.Segment
import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.domain.model.Template
import com.arch.sns.core.domain.model.TemplateField
import com.arch.sns.core.domain.model.UserId
import com.arch.sns.core.domain.model.Visibility
import com.arch.sns.core.domain.rules.BlockCheck
import com.arch.sns.core.domain.rules.BlockDraft
import com.arch.sns.core.domain.rules.BlockProblem
import com.arch.sns.core.domain.rules.BlockRules
import com.arch.sns.core.domain.rules.Limits
import com.arch.sns.core.domain.rules.PostProblem
import com.arch.sns.core.domain.rules.PostRules
import com.arch.sns.core.domain.rules.RawField
import com.arch.sns.core.domain.rules.takeCodePoints

enum class WritingMode { Inline, Block }

sealed interface ComposerSource {
    data object New : ComposerSource
    data object Draft : ComposerSource
    data class Edit(val postId: String) : ComposerSource
}

/** 작성 중 장. localId는 이 글 안에서만 쓴다. */
sealed interface DraftFrame {
    val id: String

    /**
     * [uploading]이 true면 Storage 경로가 아직이다. 발행은 전부 false가 된 뒤에 보낸다.
     */
    data class Photo(
        override val id: String,
        val storagePath: String,
        val uploading: Boolean = false,
        val uploadFailed: Boolean = false,
        /** 사진 캡션(40자, 한 줄). 피드·글 상세의 캡션 줄에 보인다. 비면 없음. */
        val caption: String = "",
    ) : DraftFrame

    /** 이 글에서 발행한 블록. 본문 아래 링크가 있다. [pending]이면 발행 안내 3초 중(흐린 pill, 되돌리면 빠짐). */
    data class PublishedBlock(
        override val id: String,
        val keyword: String,
        val title: String,
        val fields: List<RawField>,
        val serverBlockId: String? = null,
        val pending: Boolean = false,
        /** 남의 블록을 복사해 고쳐 만든 블록이면 원작 블록 id(2026-11-05). */
        val forkOf: String? = null,
        /** 같은 이름의 내 블록이 있어도 같은 기록으로 추가해 발행한다(2026-11-10). */
        val asRecord: Boolean = false,
    ) : DraftFrame

    /** 링크한 기존 블록. 본문 아래 링크 없음. */
    data class LinkedBlock(
        override val id: String,
        val keyword: String,
        val title: String,
        val fields: List<RawField>,
        val blockId: String,
    ) : DraftFrame
}

/** 블록 모드 editing, 또는 닫힘 확인 중인 묶음. */
data class EditingBlock(
    val keyword: String,
    val title: String,
    val fields: List<RawField>,
)

sealed interface Pending {
    /**
     * 3초 발행 안내. body에는 문법이 빠져 있고, undoBody로 되돌린다.
     * 안내 중에도 본문은 받는다. [bodyAtNotice]는 안내를 띄운 때의 본문으로, 되돌릴 때 그 뒤에 이어 쓴 글을 찾는 데 쓴다.
     */
    data class Notice(
        val block: EditingBlock,
        val undoBody: String,
        val frameId: String? = null,
        val bodyAtNotice: String = "",
        /** 안내를 띄우며 장 줄에 바로 넣은 장. 끝나면 확정, 되돌리면 뺀다. */
        val placedFrameId: String? = null,
        /** 고치기(또는 복사해 고치기)로 다시 펼친 블록이면 고치기 전 장. 되돌리면 이것으로 돌려놓는다. */
        val previousFrame: DraftFrame? = null,
        val previousTemplates: List<Template> = emptyList(),
    ) : Pending

    data class NeedTitle(
        val block: EditingBlock,
        val undoBody: String,
        val remainingBody: String,
        val frameId: String? = null,
    ) : Pending

    /** 내 블록에 같은 키워드·타이틀이 있음. */
    data class DuplicateName(
        val block: EditingBlock,
        val undoBody: String,
        val remainingBody: String,
        val frameId: String? = null,
        val existingId: String,
    ) : Pending
}

sealed interface ComposerEffect {
    data class OpenTemplateSheet(val keyword: String) : ComposerEffect
    data class AskTitle(val keyword: String) : ComposerEffect
    data class AskDuplicateName(val keyword: String, val title: String, val existingId: String) : ComposerEffect
    data object ShowPublishNotice : ComposerEffect
    data class LookupBlock(val keyword: String, val title: String) : ComposerEffect
    data class UploadPhoto(val localId: String, val path: String) : ComposerEffect
    data object Publish : ComposerEffect
}

/** 복사해 고치는 중인 남의 블록 장. [frameId] 장을 닫으면 새 내 블록으로 바뀐다. */
data class ForkSource(val frameId: String, val blockId: String)

/** 내 발행 블록 이름. 같은 이름 판별용. */
/** 내 블록. [parentId]는 상위 기록 id(없으면 null). 같은 기록은 분류·타이틀·상위가 같은 것(2026-11-16). */
data class OwnedBlock(val id: String, val keyword: String, val title: String, val parentId: String? = null)

data class ReduceResult(
    val state: ComposerState,
    val effects: List<ComposerEffect> = emptyList(),
)

data class ComposerState(
    val source: ComposerSource = ComposerSource.New,
    /** 작성 화면을 열 때 만든 글 id. 사진 경로와 발행 요청이 이 값을 쓴다. */
    val postId: String = "",
    val title: String = "",
    val body: String = "",
    val visibility: Visibility = Visibility.Public,
    val frames: List<DraftFrame> = emptyList(),
    /** 장 크게 보기에서 보고 있는 장. 없으면 크게 보기를 닫은 상태. */
    val current: Int? = null,
    /** 발행을 눌렀는데 사진이 아직 올라가는 중. 다 올라가면 발행 효과를 낸다. */
    val awaitingUpload: Boolean = false,
    val mode: WritingMode = WritingMode.Inline,
    val editing: EditingBlock? = null,
    val editingFrameId: String? = null,
    /** 복사해 고치는 중이면 그 장과 원작 블록. */
    val forkSource: ForkSource? = null,
    val pending: Pending? = null,
    val templates: List<Template> = emptyList(),
    /** 내 블록 키워드·타이틀. ViewModel이 BlockLookup으로 채운다. */
    val ownedBlocks: List<OwnedBlock> = emptyList(),
    /**
     * 장소 칸에서 고른 장소. 본문·칸에는 이름만 적히고, 발행할 때 이름이 같은 값에 주소·좌표·카카오 id를 붙인다.
     * 이름을 바꾸면 맞는 것이 없어 확인 안 된 장소가 된다(명세 "장소 자료형").
     */
    val places: Map<String, com.arch.sns.core.domain.model.FieldValue.Place> = emptyMap(),
    /** 블록 자료형 칸에서 고른 블록. 칸에는 `@키워드 타이틀` 글자만, 발행할 때 같은 글자에 블록 id를 붙인다. */
    val blockRefs: Map<String, com.arch.sns.core.domain.model.FieldValue.BlockRef> = emptyMap(),
    val problems: List<BlockProblem> = emptyList(),
    val postProblems: List<PostProblem> = emptyList(),
    val publishing: Boolean = false,
) {
    val locked: Boolean get() = pending is Pending.Notice

    /** 본문 아래 링크: 이 글에서 발행한 블록만. */
    val bodyLinks: List<DraftFrame.PublishedBlock>
        get() = frames.filterIsInstance<DraftFrame.PublishedBlock>()

    val photoCount: Int get() = frames.count { it is DraftFrame.Photo }
    val blockCount: Int get() = frames.count { it is DraftFrame.PublishedBlock || it is DraftFrame.LinkedBlock }
    /** 아직 Storage에 안 올라간 사진이 있으면 true. */
    val photosUploading: Boolean get() = frames.any { it is DraftFrame.Photo && it.uploading }
    val hasFailedPhoto: Boolean get() = frames.any { it is DraftFrame.Photo && it.uploadFailed }

    val hasContent: Boolean
        get() = title.isNotBlank() || body.isNotBlank() || frames.isNotEmpty() || editing != null
}

sealed interface ComposerEvent {
    data class Start(val source: ComposerSource, val seed: ComposerState = ComposerState()) : ComposerEvent
    data class SetTitle(val value: String) : ComposerEvent
    data class EditBody(val value: String) : ComposerEvent
    data class SetMode(val mode: WritingMode) : ComposerEvent
    data class UpdateField(val index: Int, val raw: String) : ComposerEvent
    /** 블록 모드에서 칸을 더한다. raw는 값 초안. */
    data class AddField(val key: String, val typeLabel: String, val raw: String = "") : ComposerEvent
    /** 블록 모드에서 칸을 뺀다. */
    data class RemoveField(val index: Int) : ComposerEvent
    data class SetBlockTitle(val title: String) : ComposerEvent
    data class AddPhoto(val id: String, val storagePath: String) : ComposerEvent
    /** 사진 업로드 성공. 장 줄의 해당 사진 경로를 바꾼다. */
    data class PhotoReady(val localId: String, val storagePath: String) : ComposerEvent
    data class PhotoFailed(val localId: String, val message: String) : ComposerEvent
    data class RetryPhoto(val localId: String) : ComposerEvent
    /**
     * 키워드 후보나 "+ 새 기록 추가"를 고름. 지금 모드(최근 모드)로 연다.
     * [atLine]은 치던 `@조각`이 있는 줄. 그 줄을 바꾸고, 없으면 마지막 줄의 `@조각`을, 그것도 없으면 본문 끝에 연다.
     */
    data class StartNewBlock(val id: String, val keyword: String, val atLine: Int? = null) : ComposerEvent
    /**
     * 블록 버튼. 지금 모드 그대로 연다(2026-11-04: 모드를 말없이 바꾸지 않는다).
     * 블록 모드면 빈 카드(키워드 칸부터), 인라인이면 본문 끝에 `@` 줄을 두어 키워드 검색 목록이 뜨게 한다.
     */
    data object OpenBlankBlock : ComposerEvent
    /** 빈 블록 카드의 키워드를 정함. 양식이 있으면 칸을 채우고, 없으면 칸 없이 둔다. */
    data class SetBlockKeyword(val keyword: String) : ComposerEvent
    /** 열린 블록을 버린다. 새 블록이면 없애고, 다시 펼친 블록이면 고친 것을 버리고 장은 마지막 발행 그대로. */
    data object DiscardOpenBlock : ComposerEvent
    /** 새 블록의 타이틀을 치다가 기존 블록 후보를 고름. 열던 새 블록은 버리고 그 블록을 링크한다. */
    data class LinkInsteadOfNew(
        val blockId: String,
        val keyword: String,
        val title: String,
        val fields: List<RawField>,
    ) : ComposerEvent
    data class AddLinkedBlock(
        val id: String,
        val blockId: String,
        val keyword: String,
        val title: String,
        val fields: List<RawField>,
    ) : ComposerEvent
    data class OpenFrameDetail(val index: Int) : ComposerEvent
    data object CloseFrameDetail : ComposerEvent
    data class MoveFrame(val from: Int, val to: Int) : ComposerEvent
    data object RemoveCurrentFrame : ComposerEvent
    /** 장 상세 밖(작성 미리보기)에서 고른 장을 뺀다. current는 건드리지 않는다. */
    data class RemoveFrameAt(val index: Int) : ComposerEvent
    data class ReopenPublished(val frameId: String) : ComposerEvent
    /** 남의 블록 장을 내 블록으로 복사해 고치기(2026-11-05). [fields]는 원작의 칸(비면 장에 있는 칸). */
    data class ForkLinked(val frameId: String, val fields: List<RawField> = emptyList()) : ComposerEvent
    data object CloseEditingBlock : ComposerEvent
    data object NoticeElapsed : ComposerEvent
    data object UndoNotice : ComposerEvent
    data class ProvideTitle(val title: String) : ComposerEvent
    /** 같은 이름: 기존 블록을 링크한다. */
    data object ResolveDuplicateLink : ComposerEvent
    /** 같은 이름: 타이틀을 바꾼다. */
    data object ResolveDuplicateRename : ComposerEvent
    /**
     * 같은 이름: 같은 기록으로 추가한다(2026-11-10). 닫을 때 물었으면 그 블록을 장 줄에 넣고,
     * 발행 뒤 서버가 물었으면([keyword]·[title]) 그 이름의 새 블록 장을 같은 기록으로 표시한다.
     */
    data class ResolveDuplicateRecord(val keyword: String? = null, val title: String? = null) : ComposerEvent
    data class SyncOwnedBlocks(val blocks: List<OwnedBlock>) : ComposerEvent
    /** 사진 장의 캡션을 고침(40자, 줄바꿈은 띄어쓰기로). */
    data class SetPhotoCaption(val frameId: String, val caption: String) : ComposerEvent
    /** 장소 칸에서 카카오 검색 결과를 고름. 칸의 글자는 화면이 이름으로 바꾼다. */
    data class PickPlace(val place: com.arch.sns.core.domain.model.FieldValue.Place) : ComposerEvent
    data class PickBlockRef(val ref: com.arch.sns.core.domain.model.FieldValue.BlockRef) : ComposerEvent
    data class SaveTemplate(val keyword: String, val fields: List<TemplateField>) : ComposerEvent
    data object DismissTemplateSheet : ComposerEvent
    data object ToggleVisibility : ComposerEvent
    data object PublishPost : ComposerEvent
    data object PublishSucceeded : ComposerEvent
    data class PublishFailed(val message: String) : ComposerEvent

    // 화면 호환용 별칭
    data class SelectFrame(val index: Int) : ComposerEvent
    data class MoveFrameBy(val delta: Int) : ComposerEvent
    data object RemoveFrame : ComposerEvent
    data class OpenPublishedLink(val frameId: String) : ComposerEvent
    data object RequestCloseBlock : ComposerEvent
    data object ConfirmPublishBlock : ComposerEvent
    data object UndoPublishBlock : ComposerEvent
    data object DismissUnseen : ComposerEvent
    data class AddBlockFromTemplate(val id: String, val keyword: String) : ComposerEvent
    data class AddExistingBlock(
        val id: String,
        val keyword: String,
        val title: String,
        val fields: List<RawField>,
    ) : ComposerEvent
}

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
                    else -> ReduceResult(state)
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
                    else -> return ReduceResult(state)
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
                    else -> return ReduceResult(state)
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

    private fun ok(state: ComposerState, vararg effects: ComposerEffect) =
        ReduceResult(state, effects.toList())

    private fun editBody(state: ComposerState, next: String): ReduceResult {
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
    private fun openInBlockMode(state: ComposerState): ReduceResult {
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
    private fun absorbOpenBlock(state: ComposerState): ComposerState {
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
    private fun headFinished(body: String, block: Segment.Block): Boolean {
        val lines = body.split('\n')
        return block.startLine < lines.lastIndex || lines[block.startLine].endsWith(" ")
    }

    private data class ExpandedBody(val body: String, val openSheet: String? = null)

    private fun expandKnownTemplate(before: String, after: String, templates: List<Template>): ExpandedBody {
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
    private fun newlineBreak(before: String, after: String): Int? {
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

    private fun beginClose(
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
    private fun draftParentId(state: ComposerState, block: EditingBlock): String? {
        val template = state.templates.find { it.keyword == block.keyword }?.fields.orEmpty()
        val field = block.fields.firstOrNull { f ->
            val type = f.typeLabel?.let { com.arch.sns.core.domain.model.FieldType.parse(it) } ?: template.find { it.key == f.key }?.type
            type == com.arch.sns.core.domain.model.FieldType.Parent
        } ?: return null
        return state.blockRefs[field.raw.trim()]?.blockId
    }

    /** 같은 분류·타이틀(띄어쓰기·대소문자 무시)의 내 블록들. 지금 다시 펼친 그 장은 뺀다. 상위는 보지 않는다. */
    private fun sameNameBlocks(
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

    private fun setMode(state: ComposerState, mode: WritingMode): ComposerState {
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

    private fun updateField(state: ComposerState, index: Int, raw: String): ComposerState {
        val editing = state.editing ?: return state
        val fields = editing.fields.toMutableList()
        val field = fields.getOrNull(index) ?: return state
        fields[index] = field.copy(raw = raw)
        return state.copy(editing = editing.copy(fields = fields), problems = emptyList())
    }

    private fun addField(state: ComposerState, key: String, typeLabel: String, raw: String): ComposerState {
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

    private fun removeField(state: ComposerState, index: Int): ComposerState {
        val editing = state.editing ?: return state
        if (state.mode != WritingMode.Block) return state
        if (index !in editing.fields.indices) return state
        val fields = editing.fields.toMutableList().also { it.removeAt(index) }
        return state.copy(editing = editing.copy(fields = fields), problems = emptyList())
    }

    private fun addPhoto(state: ComposerState, id: String, path: String): ReduceResult {
        if (state.photoCount >= Limits.PHOTOS_PER_POST) return ReduceResult(state)
        if (state.frames.any { it.id == id }) return ReduceResult(state)
        val next = insertFrame(state, DraftFrame.Photo(id, path, uploading = true))
        return ok(next, ComposerEffect.UploadPhoto(id, path))
    }

    private fun onPhotoReady(state: ComposerState, localId: String, storagePath: String): ReduceResult {
        val frames = state.frames.map { frame ->
            if (frame is DraftFrame.Photo && frame.id == localId) {
                frame.copy(storagePath = storagePath, uploading = false, uploadFailed = false)
            } else {
                frame
            }
        }
        val next = state.copy(frames = frames)
        if (next.awaitingUpload && !next.photosUploading && !next.hasFailedPhoto) {
            return ok(next.copy(awaitingUpload = false, publishing = true), ComposerEffect.Publish)
        }
        return ok(next)
    }

    private fun markPhotoFailed(state: ComposerState, localId: String): ComposerState {
        val frames = state.frames.map { frame ->
            if (frame is DraftFrame.Photo && frame.id == localId) {
                frame.copy(uploading = false, uploadFailed = true)
            } else {
                frame
            }
        }
        return state.copy(frames = frames, awaitingUpload = false)
    }

    private fun retryPhoto(state: ComposerState, localId: String): ReduceResult {
        val photo = state.frames.filterIsInstance<DraftFrame.Photo>().find { it.id == localId && it.uploadFailed }
            ?: return ReduceResult(state)
        val frames = state.frames.map { frame ->
            if (frame is DraftFrame.Photo && frame.id == localId) {
                frame.copy(uploading = true, uploadFailed = false)
            } else {
                frame
            }
        }
        return ok(state.copy(frames = frames), ComposerEffect.UploadPhoto(localId, photo.storagePath))
    }

    private fun startNewBlock(state: ComposerState, id: String, keyword: String, atLine: Int?): ReduceResult {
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
    private fun dropTemplateOfChangedHead(state: ComposerState, next: String): String {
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
    private fun isAtFragment(line: String): Boolean =
        line.startsWith("@") && line.none { it.isWhitespace() || it == ':' }

    /** 마지막 줄이 치는 중인 `@조각`(띄어쓰기 없음)이면 지운다. */
    private fun dropTypingAt(body: String): String {
        val lines = body.split('\n')
        if (!isAtFragment(lines.last())) return body
        return lines.dropLast(1).joinToString("\n").trimEnd()
    }

    private fun openBlankBlock(state: ComposerState): ComposerState {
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

    private fun setBlockKeyword(state: ComposerState, raw: String): ReduceResult {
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

    private fun discardOpenBlock(state: ComposerState): ComposerState {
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

    private fun openBlockOf(body: String): Segment.Block? =
        Grammar.parse(body).filterIsInstance<Segment.Block>().firstOrNull { it.close == Close.Open }

    /** 타이틀 후보에서 기존 블록을 고름. 열던 새 블록(다시 펼친 블록은 아님)을 버리고 링크를 맨 뒤에 붙인다. */
    private fun linkInsteadOfNew(state: ComposerState, event: ComposerEvent.LinkInsteadOfNew): ComposerState {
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

    /** 더한 장은 늘 장 줄 맨 뒤에 붙는다. */
    private fun insertFrame(state: ComposerState, frame: DraftFrame): ComposerState {
        if (state.frames.any { it.id == frame.id }) return state
        if ((frame is DraftFrame.PublishedBlock || frame is DraftFrame.LinkedBlock) &&
            state.blockCount >= Limits.BLOCKS_PER_POST
        ) {
            return state
        }
        return state.copy(frames = state.frames + frame)
    }

    private fun moveFrameTo(state: ComposerState, from: Int, to: Int): ComposerState {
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

    private fun moveFrameBy(state: ComposerState, delta: Int): ComposerState {
        val from = state.current ?: return state
        return moveFrameTo(state, from, from + delta)
    }

    private fun removeFrame(state: ComposerState): ComposerState {
        if (state.frames.isEmpty()) return state
        val index = (state.current ?: 0).coerceIn(state.frames.indices)
        return removeFrameAt(state, index)
    }

    private fun removeFrameAt(state: ComposerState, index: Int): ComposerState {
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

    private fun reopen(state: ComposerState, frameId: String): ComposerState {
        val frame = state.frames.filterIsInstance<DraftFrame.PublishedBlock>().find { it.id == frameId }
            ?: return state
        return openFrameForEdit(state.copy(forkSource = null), frameId, EditingBlock(frame.keyword, frame.title, frame.fields))
    }

    /**
     * 남의 블록 장을 복사해 고친다(2026-11-05). 원작은 그대로 두고, 닫으면 같은 자리에 새 내 블록 장이 들어선다.
     * 되돌리면 원작 링크 장으로 돌아간다.
     */
    private fun fork(state: ComposerState, frameId: String, fields: List<RawField>): ComposerState {
        val frame = state.frames.filterIsInstance<DraftFrame.LinkedBlock>().find { it.id == frameId }
            ?: return state
        val live = EditingBlock(frame.keyword, frame.title, fields.ifEmpty { frame.fields })
        return openFrameForEdit(state.copy(forkSource = ForkSource(frameId, frame.blockId)), frameId, live)
    }

    private fun openFrameForEdit(state: ComposerState, frameId: String, live: EditingBlock): ComposerState {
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

    private fun closeEditing(state: ComposerState): ReduceResult {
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

    private fun settleNotice(state: ComposerState): ReduceResult {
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

    private fun undoNotice(raw: ComposerState): ReduceResult {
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

    private fun provideTitle(state: ComposerState, title: String): ReduceResult {
        val need = state.pending as? Pending.NeedTitle ?: return ReduceResult(state)
        val trimmed = title.trim().takeCodePoints(Limits.BLOCK_TITLE)
        if (trimmed.isEmpty()) return ReduceResult(state)
        val block = need.block.copy(title = trimmed)
        return beginClose(state, block, need.undoBody, need.remainingBody, need.frameId)
    }

    /** 블록을 장 줄에 바로 넣고(흐리게) 발행 안내를 띄운다. 안내가 끝나면 확정, 되돌리면 뺀다. */
    private fun placeWithNotice(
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

    private fun resolveDuplicateRecord(state: ComposerState, event: ComposerEvent.ResolveDuplicateRecord): ReduceResult {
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

    private fun resolveDuplicateLink(state: ComposerState): ReduceResult {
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

    private fun resolveDuplicateRename(state: ComposerState): ReduceResult {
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

    private fun placeBlock(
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

    private fun saveTemplate(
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
    private fun commitOpenBlocks(state: ComposerState): ReduceResult {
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

    private fun ReduceResult.canLeaveWriting(): Boolean =
        effects.isEmpty() &&
            state.pending == null &&
            state.problems.isEmpty() &&
            state.postProblems.isEmpty()

    private fun publishPost(state: ComposerState): ReduceResult {
        val prepared = commitOpenBlocks(state)
        if (!prepared.canLeaveWriting()) return prepared
        val next = prepared.state
        if (next.hasFailedPhoto) return ok(next.copy(publishing = false, awaitingUpload = false))
        if (next.photosUploading) return ok(next.copy(awaitingUpload = true, publishing = false))
        return ok(next.copy(awaitingUpload = false, publishing = true), ComposerEffect.Publish)
    }

    /** 열린 블록 안에서 엔터를 친 `@` 줄을 링크로 처리하고 그 줄을 본문에서 지운다. 블록은 열린 채로 둔다. */
    private fun consumeLinkLines(state: ComposerState, body: String): ReduceResult {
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

    private fun firstClosed(body: String): Segment.Block? =
        Grammar.parse(body).filterIsInstance<Segment.Block>().firstOrNull { it.close != Close.Open }

    private fun firstOpen(body: String): Segment.Block? =
        Grammar.parse(body).filterIsInstance<Segment.Block>().firstOrNull { it.close == Close.Open }
            ?: Grammar.parse(body).filterIsInstance<Segment.Block>().firstOrNull()

    private fun remainingAfter(body: String, block: Segment.Block): String {
        val lines = body.split('\n')
        val before = lines.subList(0, block.startLine).dropLastWhile { it.isBlank() }
        val after = if (block.endLine < lines.size) {
            lines.subList(block.endLine, lines.size).dropWhile { it.isBlank() }
        } else {
            emptyList()
        }
        return (before + after).joinToString("\n").trim()
    }

    private fun absorbTemplate(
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

    private fun tableKeysFor(type: com.arch.sns.core.domain.model.FieldType, raw: String): List<String> =
        if (type is com.arch.sns.core.domain.model.FieldType.Table) Grammar.tableKeysOf(raw) else emptyList()

    private fun applyTemplateLines(body: String, keyword: String, fields: List<TemplateField>): String {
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
}

/** 화면·브릿지 호환 별칭 */
typealias LiveBlock = EditingBlock
