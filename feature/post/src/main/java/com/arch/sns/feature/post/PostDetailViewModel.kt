package com.arch.sns.feature.post

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arch.sns.core.data.AddCommentUseCase
import com.arch.sns.core.data.AppealUseCase
import com.arch.sns.core.data.CuratorFormStore
import com.arch.sns.core.data.DeletePostResult
import com.arch.sns.core.data.DeletePostUseCase
import com.arch.sns.core.data.ObserveCommentsUseCase
import com.arch.sns.core.data.ObservePostReadUseCase
import com.arch.sns.core.data.PostRead
import com.arch.sns.core.data.ReportResult
import com.arch.sns.core.data.ReportUseCase
import com.arch.sns.core.data.ToggleBookmarkUseCase
import com.arch.sns.core.data.ToggleLikeUseCase
import com.arch.sns.core.domain.model.PostView
import com.arch.sns.core.domain.rules.Limits
import com.arch.sns.core.domain.rules.takeCodePoints
import com.arch.sns.core.model.Comment
import com.arch.sns.core.model.FieldForm
import com.arch.sns.core.model.NoteBlock
import com.arch.sns.core.model.Post
import com.arch.sns.core.model.ReportReason
import com.arch.sns.core.model.ReportTargetKind
import com.arch.sns.core.model.User
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface PostDetailUiState {
    data object Loading : PostDetailUiState

    data class Ready(
        val view: PostView,
        val author: User,
        val blocks: List<NoteBlock>,
        val comments: List<Comment>,
        val draft: String,
        val canSend: Boolean,
        val frameIndex: Int = 0,
        val menuOpen: Boolean = false,
        val confirmDelete: Boolean = false,
        val deleting: Boolean = false,
        val saveTemplate: SaveTemplateUi? = null,
        val notice: String? = null,
        val noticeTitle: String = "양식",
        val reportTarget: ReportTarget? = null,
        val appealTarget: ReportTarget? = null,
        val errorMessage: String? = null,
    ) : PostDetailUiState {
        /** 장·반응 줄 등 아직 model [Post]를 받는 UI용 투영. */
        val post: Post
            get() = PostRead(view, author, blocks).asModelPost()
    }

    data object Missing : PostDetailUiState

    data object Reported : PostDetailUiState

    data class Error(val message: String) : PostDetailUiState

    data object Deleted : PostDetailUiState
}

data class ReportTarget(
    val kind: ReportTargetKind,
    val id: String,
    val postId: String? = null,
)

data class SaveTemplateUi(
    val blockId: String,
    val keyword: String,
    val fields: List<FieldForm>,
    val alreadyExists: Boolean,
)

sealed interface PostDetailEvent {
    data object Like : PostDetailEvent
    data object Bookmark : PostDetailEvent
    data class DraftChanged(val value: String) : PostDetailEvent
    data object SendComment : PostDetailEvent
    data object Back : PostDetailEvent
    data class OpenAuthor(val userId: String) : PostDetailEvent
    data object Edit : PostDetailEvent
    data object OpenMenu : PostDetailEvent
    data object DismissMenu : PostDetailEvent
    data object AskDelete : PostDetailEvent
    data object CancelDelete : PostDetailEvent
    data object ConfirmDelete : PostDetailEvent
    data class SelectFrame(val index: Int) : PostDetailEvent
    data class OpenBodyLink(val blockId: String) : PostDetailEvent
    data class OpenSaveTemplate(val blockId: String) : PostDetailEvent
    data object DismissSaveTemplate : PostDetailEvent
    data class SaveTemplateAs(val keyword: String) : PostDetailEvent
    data class AbsorbTemplate(val keyword: String) : PostDetailEvent
    data object DismissNotice : PostDetailEvent
    data class OpenReport(val kind: ReportTargetKind, val id: String) : PostDetailEvent
    data object DismissReport : PostDetailEvent
    data class SubmitReport(val reason: ReportReason, val note: String) : PostDetailEvent
    data class OpenAppeal(val kind: ReportTargetKind, val id: String) : PostDetailEvent
    data object DismissAppeal : PostDetailEvent
    data class SubmitAppeal(val text: String) : PostDetailEvent
}

private data class ExtraChrome(
    val save: SaveTemplateUi?,
    val note: String?,
    val error: String?,
    val deleted: Boolean,
)

private data class SheetChrome(
    val title: String,
    val target: ReportTarget?,
    val appeal: ReportTarget?,
    val reported: Boolean,
)

private fun reportMessage(code: String): String = when (code) {
    "self" -> "내 콘텐츠는 신고할 수 없습니다"
    "private" -> "비공개 글은 신고할 수 없습니다"
    "missing" -> "대상을 찾을 수 없습니다"
    "already_reported" -> "이미 신고한 대상입니다"
    "note_required" -> "내용을 입력해 주세요"
    "not_hidden" -> "검토 중인 콘텐츠만 이의를 낼 수 있습니다"
    "already_appealed" -> "이의는 한 번만 낼 수 있습니다"
    else -> "처리하지 못했습니다"
}

private data class DetailChrome(
    val draft: String,
    val frameIndex: Int,
    val menuOpen: Boolean,
    val confirmDelete: Boolean,
    val deleting: Boolean,
    val saveTemplate: SaveTemplateUi?,
    val notice: String?,
    val noticeTitle: String,
    val errorMessage: String?,
    val deleted: Boolean,
    val reportTarget: ReportTarget?,
    val appealTarget: ReportTarget?,
    val reported: Boolean,
)

class PostDetailViewModel(
    private val postId: String,
    observePostRead: ObservePostReadUseCase,
    observeComments: ObserveCommentsUseCase,
    private val toggleLike: ToggleLikeUseCase,
    private val toggleBookmark: ToggleBookmarkUseCase,
    private val addComment: AddCommentUseCase,
    private val deletePost: DeletePostUseCase,
    private val reportContent: ReportUseCase,
    private val appealReport: AppealUseCase,
    initialFrame: Int = 0,
    ownerId: String,
) : ViewModel() {
    private val formStore = CuratorFormStore.get(ownerId)
    private val draft = MutableStateFlow("")
    private val frameIndex = MutableStateFlow(initialFrame.coerceAtLeast(0))
    private val menuOpen = MutableStateFlow(false)
    private val confirmDelete = MutableStateFlow(false)
    private val deleting = MutableStateFlow(false)
    private val saveTemplate = MutableStateFlow<SaveTemplateUi?>(null)
    private val notice = MutableStateFlow<String?>(null)
    private val noticeTitle = MutableStateFlow("양식")
    private val error = MutableStateFlow<String?>(null)
    private val deleted = MutableStateFlow(false)
    private val reportTarget = MutableStateFlow<ReportTarget?>(null)
    private val appealTarget = MutableStateFlow<ReportTarget?>(null)
    private val reported = MutableStateFlow(false)
    private var latestRead: PostRead? = null

    private val chrome = combine(
        combine(draft, frameIndex, menuOpen, confirmDelete, deleting) { d, index, menu, askDelete, isDeleting ->
            DetailChrome(
                draft = d,
                frameIndex = index,
                menuOpen = menu,
                confirmDelete = askDelete,
                deleting = isDeleting,
                saveTemplate = null,
                notice = null,
                noticeTitle = "양식",
                errorMessage = null,
                deleted = false,
                reportTarget = null,
                appealTarget = null,
                reported = false,
            )
        },
        combine(saveTemplate, notice, error, deleted) { save, note, err, isDeleted ->
            ExtraChrome(save, note, err, isDeleted)
        },
        combine(noticeTitle, reportTarget, appealTarget, reported) { title, target, appeal, filed ->
            SheetChrome(title, target, appeal, filed)
        },
    ) { base, extra, sheets ->
        base.copy(
            saveTemplate = extra.save,
            notice = extra.note,
            noticeTitle = sheets.title,
            errorMessage = extra.error,
            deleted = extra.deleted,
            reportTarget = sheets.target,
            appealTarget = sheets.appeal,
            reported = sheets.reported,
        )
    }

    val uiState: StateFlow<PostDetailUiState> = combine(
        observePostRead(postId),
        observeComments(postId),
        chrome,
    ) { read, comments, ui ->
        latestRead = read
        when {
            ui.deleted -> PostDetailUiState.Deleted
            ui.reported && read == null -> PostDetailUiState.Reported
            read == null -> PostDetailUiState.Missing
            else -> {
                val model = read.asModelPost()
                val max = model.displayFrames().lastIndex.coerceAtLeast(0)
                PostDetailUiState.Ready(
                    view = read.view,
                    author = read.author,
                    blocks = read.blocks,
                    comments = comments,
                    draft = ui.draft,
                    canSend = ui.draft.isNotBlank(),
                    frameIndex = ui.frameIndex.coerceIn(0, max),
                    menuOpen = ui.menuOpen,
                    confirmDelete = ui.confirmDelete,
                    deleting = ui.deleting,
                    saveTemplate = ui.saveTemplate,
                    notice = ui.notice,
                    noticeTitle = ui.noticeTitle,
                    reportTarget = ui.reportTarget,
                    appealTarget = ui.appealTarget,
                    errorMessage = ui.errorMessage,
                )
            }
        }
    }.catch { emit(PostDetailUiState.Error(it.message ?: "글을 불러오지 못했어요.")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PostDetailUiState.Loading)

    fun onEvent(event: PostDetailEvent) {
        when (event) {
            PostDetailEvent.Like -> viewModelScope.launch { runCatching { toggleLike(postId) } }
            PostDetailEvent.Bookmark -> viewModelScope.launch { runCatching { toggleBookmark(postId) } }
            is PostDetailEvent.DraftChanged -> {
                draft.value = event.value.takeCodePoints(Limits.COMMENT)
                error.value = null
            }
            PostDetailEvent.SendComment -> sendComment()
            PostDetailEvent.OpenMenu -> menuOpen.value = true
            PostDetailEvent.DismissMenu -> menuOpen.value = false
            PostDetailEvent.AskDelete -> {
                menuOpen.value = false
                confirmDelete.value = true
            }
            PostDetailEvent.CancelDelete -> confirmDelete.value = false
            PostDetailEvent.ConfirmDelete -> delete()
            is PostDetailEvent.SelectFrame -> frameIndex.value = event.index
            is PostDetailEvent.OpenBodyLink -> openBodyLink(event.blockId)
            is PostDetailEvent.OpenSaveTemplate -> openSaveTemplate(event.blockId)
            PostDetailEvent.DismissSaveTemplate -> saveTemplate.value = null
            is PostDetailEvent.SaveTemplateAs -> saveAs(event.keyword)
            is PostDetailEvent.AbsorbTemplate -> absorb(event.keyword)
            PostDetailEvent.DismissNotice -> notice.value = null
            is PostDetailEvent.OpenReport -> {
                menuOpen.value = false
                reportTarget.value = ReportTarget(event.kind, event.id, postId)
            }
            PostDetailEvent.DismissReport -> reportTarget.value = null
            is PostDetailEvent.SubmitReport -> submitReport(event.reason, event.note)
            is PostDetailEvent.OpenAppeal -> appealTarget.value = ReportTarget(event.kind, event.id, postId)
            PostDetailEvent.DismissAppeal -> appealTarget.value = null
            is PostDetailEvent.SubmitAppeal -> submitAppeal(event.text)
            PostDetailEvent.Back, is PostDetailEvent.OpenAuthor, PostDetailEvent.Edit -> Unit
        }
    }

    private fun submitReport(reason: ReportReason, note: String) {
        val target = reportTarget.value ?: return
        reportTarget.value = null
        viewModelScope.launch {
            when (val result = reportContent(target.kind, target.id, reason, note, target.postId)) {
                ReportResult.Ok -> {
                    if (target.kind == ReportTargetKind.Post) {
                        reported.value = true
                    } else {
                        showNotice("신고", "신고했습니다. 이제 보이지 않습니다.")
                    }
                }
                is ReportResult.Err -> showNotice("신고", reportMessage(result.code))
            }
        }
    }

    private fun submitAppeal(text: String) {
        val target = appealTarget.value ?: return
        appealTarget.value = null
        viewModelScope.launch {
            when (val result = appealReport(target.kind, target.id, text, target.postId)) {
                ReportResult.Ok -> showNotice("이의 제기", "이의를 접수했습니다. 7일 안에 답합니다.")
                is ReportResult.Err -> showNotice("이의 제기", reportMessage(result.code))
            }
        }
    }

    private fun showNotice(title: String, message: String) {
        noticeTitle.value = title
        notice.value = message
    }

    private fun openBodyLink(blockId: String) {
        val post = latestRead?.asModelPost() ?: return
        val index = post.displayFrames().indexOfFirst { frame ->
            frame.blockId == blockId || frame.id == blockId || post.blockFor(frame)?.id == blockId
        }
        if (index >= 0) frameIndex.value = index
    }

    private fun openSaveTemplate(blockId: String) {
        val block = latestRead?.blocks?.find { it.id == blockId } ?: return
        // 테이블 칸은 그 블록의 표 키도 양식에 담는다(값은 따라오지 않음).
        val fields = block.fields.map { filled ->
            if (filled.form.kind == com.arch.sns.core.model.FieldKind.Table) {
                filled.form.copy(tableKeys = com.arch.sns.core.domain.grammar.Grammar.tableKeysOf(filled.value))
            } else {
                filled.form
            }
        }
        val exists = formStore.all().any { it.keyword == block.keyword }
        saveTemplate.value = SaveTemplateUi(
            blockId = block.id,
            keyword = block.keyword,
            fields = fields,
            alreadyExists = exists,
        )
    }

    private fun saveAs(keyword: String) {
        val sheet = saveTemplate.value ?: return
        if (keyword.isBlank()) return
        formStore.save(keyword, sheet.fields)
        saveTemplate.value = null
        showNotice("양식", "@$keyword 양식을 저장했습니다")
    }

    private fun absorb(keyword: String) {
        val sheet = saveTemplate.value ?: return
        formStore.absorb(keyword, sheet.fields)
        saveTemplate.value = null
        showNotice("양식", "@$keyword 양식에 키를 더했습니다")
    }

    private fun sendComment() {
        val body = draft.value
        if (body.isBlank()) return
        viewModelScope.launch {
            addComment(postId, body)
                .onSuccess {
                    draft.value = ""
                    error.value = null
                }
                .onFailure { error.value = it.message }
        }
    }

    private fun delete() {
        if (deleting.value) return
        deleting.value = true
        viewModelScope.launch {
            when (val result = deletePost(postId)) {
                DeletePostResult.Ok -> {
                    confirmDelete.value = false
                    deleted.value = true
                }
                is DeletePostResult.Err -> {
                    deleting.value = false
                    confirmDelete.value = false
                    error.value = when (result.code) {
                        "not_owner" -> "이 글을 지울 수 없습니다"
                        else -> result.message.ifBlank { "삭제에 실패했습니다" }
                    }
                }
            }
        }
    }
}
