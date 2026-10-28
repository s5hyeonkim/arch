package com.arch.sns.feature.post

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arch.sns.core.data.AddCommentUseCase
import com.arch.sns.core.data.ObserveCommentsUseCase
import com.arch.sns.core.data.ObservePostUseCase
import com.arch.sns.core.data.ToggleLikeUseCase
import com.arch.sns.core.model.Comment
import com.arch.sns.core.model.Post
import com.arch.sns.core.model.PostRules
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
        val post: Post,
        val comments: List<Comment>,
        val draft: String,
        val canSend: Boolean,
        val errorMessage: String? = null,
    ) : PostDetailUiState

    data object Missing : PostDetailUiState

    data class Error(val message: String) : PostDetailUiState
}

sealed interface PostDetailEvent {
    data object Like : PostDetailEvent

    data class DraftChanged(val value: String) : PostDetailEvent

    data object SendComment : PostDetailEvent

    data object Back : PostDetailEvent

    data class OpenAuthor(val userId: String) : PostDetailEvent
}

class PostDetailViewModel(
    private val postId: String,
    observePost: ObservePostUseCase,
    observeComments: ObserveCommentsUseCase,
    private val toggleLike: ToggleLikeUseCase,
    private val addComment: AddCommentUseCase,
) : ViewModel() {
    private val draft = MutableStateFlow("")
    private val error = MutableStateFlow<String?>(null)

    val uiState: StateFlow<PostDetailUiState> = combine(
        observePost(postId),
        observeComments(postId),
        draft,
        error,
    ) { post, comments, draftText, errorMessage ->
        if (post == null) {
            PostDetailUiState.Missing
        } else {
            PostDetailUiState.Ready(
                post = post,
                comments = comments,
                draft = draftText,
                canSend = draftText.isNotBlank(),
                errorMessage = errorMessage,
            )
        }
    }.catch { emit(PostDetailUiState.Error(it.message ?: "글을 불러오지 못했어요.")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PostDetailUiState.Loading)

    fun onEvent(event: PostDetailEvent) {
        when (event) {
            PostDetailEvent.Like -> viewModelScope.launch { runCatching { toggleLike(postId) } }
            is PostDetailEvent.DraftChanged -> {
                draft.value = event.value.take(PostRules.MAX_LENGTH)
                error.value = null
            }
            PostDetailEvent.SendComment -> sendComment()
            PostDetailEvent.Back, is PostDetailEvent.OpenAuthor -> Unit
        }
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
}
