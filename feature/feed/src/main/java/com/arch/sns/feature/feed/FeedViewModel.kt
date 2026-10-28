package com.arch.sns.feature.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.LoadState
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.arch.sns.core.data.LoadFeedUseCase
import com.arch.sns.core.data.ToggleLikeUseCase
import com.arch.sns.core.model.Post
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface FeedUiState {
    data object Loading : FeedUiState

    data object Success : FeedUiState

    data class Error(val message: String) : FeedUiState
}

sealed interface FeedEvent {
    data class Like(val postId: String) : FeedEvent

    data class OpenPost(val postId: String) : FeedEvent

    data class OpenAuthor(val userId: String) : FeedEvent

    data object Compose : FeedEvent

    data object Retry : FeedEvent

    data object Back : FeedEvent
}

class FeedViewModel(
    loadFeed: LoadFeedUseCase,
    private val toggleLike: ToggleLikeUseCase,
) : ViewModel() {
    val posts: Flow<PagingData<Post>> = loadFeed().cachedIn(viewModelScope)

    private val status = MutableStateFlow<FeedUiState>(FeedUiState.Loading)
    val uiState: StateFlow<FeedUiState> = status.asStateFlow()

    fun onRefreshState(state: LoadState, itemCount: Int) {
        status.value = when {
            state is LoadState.Error && itemCount == 0 ->
                FeedUiState.Error(state.error.message ?: "피드를 불러오지 못했어요.")
            state is LoadState.Loading && itemCount == 0 -> FeedUiState.Loading
            else -> FeedUiState.Success
        }
    }

    fun onEvent(event: FeedEvent) {
        if (event is FeedEvent.Like) {
            viewModelScope.launch { runCatching { toggleLike(event.postId) } }
        }
    }
}
