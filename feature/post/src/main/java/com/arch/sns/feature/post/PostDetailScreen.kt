package com.arch.sns.feature.post

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.arch.sns.core.data.SocialGraph
import com.arch.sns.core.model.Comment
import com.arch.sns.core.designsystem.PostCard
import com.arch.sns.core.designsystem.UserAvatar
import com.arch.sns.core.designsystem.toRelativeLabel

@Composable
fun PostDetailRoute(
    postId: String,
    graph: SocialGraph,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = viewModel<PostDetailViewModel>(
        key = postId,
        factory = viewModelFactory {
            initializer {
                PostDetailViewModel(
                    postId = postId,
                    observePost = graph.observePost,
                    observeComments = graph.observeComments,
                    toggleLike = graph.toggleLike,
                    addComment = graph.addComment,
                )
            }
        },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    PostDetailScreen(
        uiState = uiState,
        onEvent = { event ->
            when (event) {
                PostDetailEvent.Back -> onBack()
                is PostDetailEvent.OpenAuthor -> onOpenProfile(event.userId)
                else -> viewModel.onEvent(event)
            }
        },
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostDetailScreen(
    uiState: PostDetailUiState,
    onEvent: (PostDetailEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("글") },
                navigationIcon = {
                    IconButton(onClick = { onEvent(PostDetailEvent.Back) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        when (uiState) {
            PostDetailUiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            PostDetailUiState.Missing -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("글을 찾을 수 없어요.")
                }
            }
            is PostDetailUiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(uiState.message)
                }
            }
            is PostDetailUiState.Ready -> {
                val post = uiState.post
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                ) {
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        item {
                            PostCard(
                                post = post,
                                onOpenPost = {},
                                onOpenAuthor = { onEvent(PostDetailEvent.OpenAuthor(post.author.id)) },
                                onLike = { onEvent(PostDetailEvent.Like) },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                        }
                        if (uiState.comments.isEmpty()) {
                            item {
                                Text(
                                    text = "첫 댓글을 남겨 보세요.",
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            items(uiState.comments, key = { it.id }) { comment ->
                                CommentRow(
                                    comment = comment,
                                    onOpenAuthor = { onEvent(PostDetailEvent.OpenAuthor(comment.author.id)) },
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = uiState.draft,
                            onValueChange = { onEvent(PostDetailEvent.DraftChanged(it)) },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("댓글") },
                            maxLines = 4,
                            supportingText = uiState.errorMessage?.let { message -> { Text(message) } },
                        )
                        IconButton(onClick = { onEvent(PostDetailEvent.SendComment) }, enabled = uiState.canSend) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "댓글 올리기")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentRow(
    comment: Comment,
    onOpenAuthor: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenAuthor)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        UserAvatar(user = comment.author, size = 32.dp)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "${comment.author.displayName} · ${comment.createdAt.toRelativeLabel()}",
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                text = comment.body,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
