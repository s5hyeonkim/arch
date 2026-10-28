package com.arch.sns.feature.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.arch.sns.core.data.SocialGraph
import com.arch.sns.core.designsystem.PostCard
import com.arch.sns.core.model.Post

@Composable
fun FeedRoute(
    graph: SocialGraph,
    onBack: () -> Unit,
    onOpenPost: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    onCompose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = viewModel<FeedViewModel>(
        factory = viewModelFactory {
            initializer { FeedViewModel(graph.loadFeed, graph.toggleLike) }
        },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val posts = viewModel.posts.collectAsLazyPagingItems()
    LaunchedEffect(posts.loadState.refresh, posts.itemCount) {
        viewModel.onRefreshState(posts.loadState.refresh, posts.itemCount)
    }
    FeedScreen(
        uiState = uiState,
        posts = posts,
        onEvent = { event ->
            when (event) {
                FeedEvent.Back -> onBack()
                FeedEvent.Compose -> onCompose()
                FeedEvent.Retry -> posts.retry()
                is FeedEvent.OpenPost -> onOpenPost(event.postId)
                is FeedEvent.OpenAuthor -> onOpenProfile(event.userId)
                is FeedEvent.Like -> viewModel.onEvent(event)
            }
        },
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    uiState: FeedUiState,
    posts: LazyPagingItems<Post>,
    onEvent: (FeedEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("피드") },
                navigationIcon = {
                    IconButton(onClick = { onEvent(FeedEvent.Back) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { onEvent(FeedEvent.Compose) }) {
                Icon(Icons.Filled.Add, contentDescription = "글쓰기")
            }
        },
    ) { padding ->
        when (uiState) {
            FeedUiState.Loading -> CenterMessage(Modifier.padding(padding)) {
                CircularProgressIndicator()
            }
            is FeedUiState.Error -> CenterMessage(Modifier.padding(padding)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(text = uiState.message, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = { onEvent(FeedEvent.Retry) }) { Text("다시 시도") }
                }
            }
            FeedUiState.Success -> FeedList(
                posts = posts,
                onEvent = onEvent,
                modifier = Modifier.padding(padding),
            )
        }
    }
}

@Composable
private fun FeedList(
    posts: LazyPagingItems<Post>,
    onEvent: (FeedEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (posts.itemCount == 0 && posts.loadState.refresh is LoadState.NotLoading) {
        CenterMessage(modifier) {
            Text(text = "아직 글이 없어요.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn(modifier = modifier.fillMaxSize()) {
        items(
            count = posts.itemCount,
            key = posts.itemKey { it.id },
        ) { index ->
            val post = posts[index] ?: return@items
            PostCard(
                post = post,
                onOpenPost = { onEvent(FeedEvent.OpenPost(post.id)) },
                onOpenAuthor = { onEvent(FeedEvent.OpenAuthor(post.author.id)) },
                onLike = { onEvent(FeedEvent.Like(post.id)) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
        }
        if (posts.loadState.append is LoadState.Loading) {
            item {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }
        if (posts.loadState.append is LoadState.Error) {
            item {
                TextButton(
                    onClick = { onEvent(FeedEvent.Retry) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("다음 글을 불러오지 못했어요")
                }
            }
        }
    }
}

@Composable
private fun CenterMessage(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        content()
    }
}
