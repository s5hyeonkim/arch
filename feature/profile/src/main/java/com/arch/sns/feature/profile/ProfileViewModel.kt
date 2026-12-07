package com.arch.sns.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arch.sns.core.data.ObserveProfileReadUseCase
import com.arch.sns.core.data.ProfileRead
import com.arch.sns.core.data.ToggleFollowUseCase
import com.arch.sns.core.data.ToggleLikeUseCase
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ProfileUiState {
    data object Loading : ProfileUiState

    data class Ready(val profile: ProfileRead) : ProfileUiState

    data object Missing : ProfileUiState

    data class Error(val message: String) : ProfileUiState
}

sealed interface ProfileEvent {
    data object ToggleFollow : ProfileEvent

    data class Like(val postId: String) : ProfileEvent

    data class OpenPost(val postId: String, val frame: Int = 0) : ProfileEvent

    data class OpenAuthor(val userId: String) : ProfileEvent

    data object Back : ProfileEvent

    data object Block : ProfileEvent
}

class ProfileViewModel(
    private val userId: String,
    observeProfileRead: ObserveProfileReadUseCase,
    private val toggleFollow: ToggleFollowUseCase,
    private val toggleLike: ToggleLikeUseCase,
) : ViewModel() {
    val uiState: StateFlow<ProfileUiState> = observeProfileRead(userId)
        .map { profile ->
            if (profile == null) ProfileUiState.Missing else ProfileUiState.Ready(profile)
        }
        .catch { emit(ProfileUiState.Error(it.message ?: "프로필을 불러오지 못했어요.")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileUiState.Loading)

    fun onEvent(event: ProfileEvent) {
        when (event) {
            ProfileEvent.ToggleFollow -> viewModelScope.launch { runCatching { toggleFollow(userId) } }
            is ProfileEvent.Like -> viewModelScope.launch { runCatching { toggleLike(event.postId) } }
            ProfileEvent.Back, ProfileEvent.Block, is ProfileEvent.OpenPost, is ProfileEvent.OpenAuthor -> Unit
        }
    }
}
