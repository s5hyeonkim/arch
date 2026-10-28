package com.arch.sns.feature.post

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arch.sns.core.data.ClearDraftUseCase
import com.arch.sns.core.data.ObserveDraftUseCase
import com.arch.sns.core.data.PublishPostUseCase
import com.arch.sns.core.data.SaveDraftUseCase
import com.arch.sns.core.data.SaveNoteDraftUseCase
import com.arch.sns.core.model.NoteDraft
import com.arch.sns.core.model.PostRules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ComposeUiState(
    val body: String = "",
    val tags: List<String> = emptyList(),
    val remaining: Int = PostRules.MAX_LENGTH,
    val canPublish: Boolean = false,
    val isSending: Boolean = false,
    val errorMessage: String? = null,
)

sealed interface SavedNote {
    data object Loading : SavedNote

    data object None : SavedNote

    data class Ready(val note: NoteDraft, val links: List<Pair<String, String>>) : SavedNote
}

sealed interface ComposeEvent {
    data class BodyChanged(val value: String) : ComposeEvent

    data class TagsChanged(val tags: List<String>) : ComposeEvent

    data object Publish : ComposeEvent

    data object SaveDraft : ComposeEvent

    data object Back : ComposeEvent
}

class ComposePostViewModel(
    private val publishPost: PublishPostUseCase,
    observeDraft: ObserveDraftUseCase,
    private val saveDraft: SaveDraftUseCase,
    private val saveNote: SaveNoteDraftUseCase,
    private val clearDraft: ClearDraftUseCase,
) : ViewModel() {
    private val state = MutableStateFlow(ComposeUiState())
    val uiState: StateFlow<ComposeUiState> = state.asStateFlow()
    private val saved = MutableStateFlow<SavedNote>(SavedNote.Loading)
    val savedNote: StateFlow<SavedNote> = saved.asStateFlow()
    private var staged: Pair<NoteDraft, List<Pair<String, String>>>? = null
    private var keepDraft = true
    private val keeper = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        viewModelScope.launch {
            val draft = observeDraft().first()
            saved.value = draft.note?.let { SavedNote.Ready(it, draft.links) } ?: SavedNote.None
        }
    }

    fun stage(draft: NoteDraft, links: List<Pair<String, String>>) {
        staged = draft to links
    }

    override fun onCleared() {
        val pending = staged
        if (keepDraft && pending != null) {
            val (draft, links) = pending
            keeper.launch { saveNote(draft, links) }
        }
        super.onCleared()
    }

    fun onEvent(event: ComposeEvent, onPublished: () -> Unit = {}) {
        val current = state.value
        when (event) {
            is ComposeEvent.BodyChanged ->
                render(body = event.value.take(PostRules.MAX_LENGTH), tags = current.tags, sending = current.isSending, error = null)
            is ComposeEvent.TagsChanged ->
                render(body = current.body, tags = event.tags, sending = current.isSending, error = null)
            ComposeEvent.SaveDraft -> viewModelScope.launch { saveDraft(current.body, current.tags) }
            ComposeEvent.Publish -> publish(onPublished)
            ComposeEvent.Back -> viewModelScope.launch { saveDraft(current.body, current.tags) }
        }
    }

    fun publish(draft: NoteDraft, onPublished: () -> Unit) {
        if (!draft.hasContent || state.value.isSending) return
        keepDraft = false
        state.update { it.copy(isSending = true, errorMessage = null) }
        viewModelScope.launch {
            publishPost.publish(draft)
                .onSuccess {
                    clearDraft()
                    onPublished()
                }
                .onFailure { error ->
                    keepDraft = true
                    state.update { it.copy(isSending = false, errorMessage = error.message) }
                }
        }
    }

    private fun publish(onPublished: () -> Unit) {
        val current = state.value
        if (!current.canPublish) return
        viewModelScope.launch {
            render(current.body, current.tags, sending = true, error = null)
            publishPost(current.body, current.tags)
                .onSuccess {
                    clearDraft()
                    onPublished()
                }
                .onFailure { error ->
                    render(current.body, current.tags, sending = false, error = error.message)
                }
        }
    }

    private fun render(body: String, tags: List<String>, sending: Boolean, error: String?) {
        state.update {
            ComposeUiState(
                body = body,
                tags = tags,
                remaining = PostRules.MAX_LENGTH - body.length,
                canPublish = body.isNotBlank() && !sending,
                isSending = sending,
                errorMessage = error,
            )
        }
    }
}
