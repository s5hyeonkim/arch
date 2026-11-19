package com.arch.sns.feature.post

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.arch.sns.core.data.SocialGraph
import com.arch.sns.core.domain.composer.ComposerEvent
import com.arch.sns.core.domain.composer.ComposerSource

@Composable
fun ComposePostRoute(
    graph: SocialGraph,
    onBack: () -> Unit,
    editPostId: String? = null,
    modifier: Modifier = Modifier,
) {
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val viewModel = viewModel<ComposePostViewModel>(
        key = editPostId ?: "compose-new",
        factory = viewModelFactory {
            initializer {
                ComposePostViewModel(
                    observeDraft = graph.observeDraft,
                    saveNote = graph.saveNote,
                    clearDraft = graph.clearDraft,
                    observePost = graph.observePostRead,
                    savedStateHandle = createSavedStateHandle(),
                    postPublisher = graph.postPublisher,
                    photos = graph.photoUploader,
                    templates = graph.templates,
                    blocks = graph.blocks,
                    ownerId = graph.currentUserId,
                    editPostId = editPostId,
                    placeSearch = graph.placeSearch,
                    modeStore = PrefsModeStore(appContext),
                )
            }
        },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showDiscard by remember { mutableStateOf(false) }
    // 글쓰기가 떠 있는 동안 블록 시트에 "장으로 넣기"를 단다(2026-11-06).
    val sheetActions = com.arch.sns.core.ui.LocalBlockSheetActions.current
    androidx.compose.runtime.DisposableEffect(sheetActions, viewModel) {
        sheetActions?.addToFrames = add@{ data ->
            // 이미 장에 있는 블록이면 다시 넣지 않는다.
            val taken = viewModel.uiState.value.composer.frames.any { frame ->
                (frame is com.arch.sns.core.domain.composer.DraftFrame.LinkedBlock && frame.blockId == data.blockId) ||
                    (frame is com.arch.sns.core.domain.composer.DraftFrame.PublishedBlock &&
                        (frame.serverBlockId == data.blockId || frame.id == data.blockId))
            }
            if (taken) return@add
            viewModel.pickLink(
                com.arch.sns.core.domain.composer.BlockSummary(
                    id = com.arch.sns.core.domain.model.BlockId(data.blockId),
                    keyword = data.keyword,
                    title = data.title,
                    mine = false,
                ),
            )
        }
        onDispose { sheetActions?.addToFrames = null }
    }
    val editing = uiState.composer.source is ComposerSource.Edit

    fun requestBack() {
        when {
            uiState.composer.current != null ->
                viewModel.dispatch(ComposerEvent.CloseFrameDetail)
            editing && uiState.composer.hasContent -> showDiscard = true
            else -> onBack()
        }
    }

    BackHandler(enabled = true, onBack = ::requestBack)

    NewPostScreen(
        uiState = uiState,
        onLoadSaved = viewModel::loadSaved,
        onStartNew = viewModel::startNew,
        onDispatch = viewModel::dispatch,
        onPublish = { viewModel.publish(onBack) },
        onBack = ::requestBack,
        onSkipPhotos = viewModel::skipPhotos,
        onPickedPhotos = viewModel::acceptPhotos,
        onPickLink = viewModel::pickLink,
        onSearchPlace = viewModel::searchPlace,
        onRequestPublicBlocks = viewModel::requestPublicBlocks,
        onLinkLine = viewModel::linkLine,
        onLinkInsteadOfNew = viewModel::linkInsteadOfNew,
        onForkLinked = viewModel::forkLinked,
        onDismissLinkCandidates = viewModel::dismissLinkCandidates,
        showDiscardConfirm = showDiscard,
        onConfirmDiscard = {
            showDiscard = false
            onBack()
        },
        onCancelDiscard = { showDiscard = false },
        modifier = modifier,
    )
}
