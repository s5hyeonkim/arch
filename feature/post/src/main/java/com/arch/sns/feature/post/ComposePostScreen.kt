package com.arch.sns.feature.post

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.arch.sns.core.data.SocialGraph

@Composable
fun ComposePostRoute(
    graph: SocialGraph,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = viewModel<ComposePostViewModel>(
        factory = viewModelFactory {
            initializer {
                ComposePostViewModel(
                    publishPost = graph.publishPost,
                    observeDraft = graph.observeDraft,
                    saveDraft = graph.saveDraft,
                    saveNote = graph.saveNote,
                    clearDraft = graph.clearDraft,
                )
            }
        },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val saved by viewModel.savedNote.collectAsStateWithLifecycle()
    NewPostScreen(
        saved = saved,
        errorMessage = uiState.errorMessage,
        onPublish = { draft -> viewModel.publish(draft, onBack) },
        onStage = viewModel::stage,
        modifier = modifier,
    )
}
