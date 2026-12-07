package com.arch.sns.core.domain.composer

import com.arch.sns.core.domain.model.Template
import com.arch.sns.core.domain.model.TemplateField
import com.arch.sns.core.domain.model.Visibility
import com.arch.sns.core.domain.rules.BlockProblem
import com.arch.sns.core.domain.rules.PostProblem
import com.arch.sns.core.domain.rules.RawField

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

