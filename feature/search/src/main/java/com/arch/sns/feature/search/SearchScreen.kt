package com.arch.sns.feature.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.arch.sns.core.data.ObserveSearchHistoryUseCase
import com.arch.sns.core.data.RememberSearchUseCase
import com.arch.sns.core.data.SearchPostsUseCase
import com.arch.sns.core.data.SocialGraph
import com.arch.sns.core.data.ToggleLikeUseCase
import com.arch.sns.core.designsystem.PostCard
import com.arch.sns.core.designsystem.TagInputField
import com.arch.sns.core.model.Post
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val tags: List<String> = emptyList(),
    val history: List<String> = emptyList(),
    val results: List<Post> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)

sealed interface SearchEvent {
    data class TagsChanged(val tags: List<String>) : SearchEvent

    data class HistoryPicked(val query: String) : SearchEvent

    data class Like(val postId: String) : SearchEvent

    data class OpenPost(val postId: String) : SearchEvent

    data class OpenAuthor(val userId: String) : SearchEvent

    data object Back : SearchEvent
}

class SearchViewModel(
    private val searchPosts: SearchPostsUseCase,
    private val toggleLike: ToggleLikeUseCase,
    observeSearchHistory: ObserveSearchHistoryUseCase,
    private val rememberSearch: RememberSearchUseCase,
) : ViewModel() {
    private val tags = MutableStateFlow<List<String>>(emptyList())
    private val state = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = state.asStateFlow()

    init {
        viewModelScope.launch {
            observeSearchHistory().collect { history ->
                state.update { it.copy(history = history) }
            }
        }
        viewModelScope.launch {
            tags.collectLatest { query ->
                if (query.isEmpty()) {
                    state.update { it.copy(tags = query, results = emptyList(), isLoading = false, errorMessage = null) }
                } else {
                    state.update { it.copy(tags = query, isLoading = true, errorMessage = null) }
                    rememberSearch(query)
                    searchPosts(query)
                        .catch { error ->
                            state.update {
                                it.copy(isLoading = false, errorMessage = error.message ?: "검색에 실패했어요.")
                            }
                        }
                        .collect { posts ->
                            state.update {
                                it.copy(tags = query, results = posts, isLoading = false, errorMessage = null)
                            }
                        }
                }
            }
        }
    }

    fun onEvent(event: SearchEvent) {
        when (event) {
            is SearchEvent.TagsChanged -> tags.value = event.tags
            is SearchEvent.HistoryPicked -> tags.value = event.query.split(',').filter { it.isNotBlank() }
            is SearchEvent.Like -> viewModelScope.launch { runCatching { toggleLike(event.postId) } }
            SearchEvent.Back, is SearchEvent.OpenPost, is SearchEvent.OpenAuthor -> Unit
        }
    }
}

@Composable
fun SearchRoute(
    graph: SocialGraph,
    onBack: () -> Unit,
    onOpenPost: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = viewModel<SearchViewModel>(
        factory = viewModelFactory {
            initializer {
                SearchViewModel(
                    searchPosts = graph.searchPosts,
                    toggleLike = graph.toggleLike,
                    observeSearchHistory = graph.observeSearchHistory,
                    rememberSearch = graph.rememberSearch,
                )
            }
        },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    SearchScreen(
        uiState = uiState,
        onEvent = { event ->
            when (event) {
                SearchEvent.Back -> onBack()
                is SearchEvent.OpenPost -> onOpenPost(event.postId)
                is SearchEvent.OpenAuthor -> onOpenProfile(event.userId)
                else -> viewModel.onEvent(event)
            }
        },
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    uiState: SearchUiState,
    onEvent: (SearchEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("태그 검색") },
                navigationIcon = {
                    IconButton(onClick = { onEvent(SearchEvent.Back) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            TagInputField(
                tags = uiState.tags,
                onTagsChange = { onEvent(SearchEvent.TagsChanged(it)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                placeholder = "커피, 와인",
            )
            when {
                uiState.errorMessage != null -> Hint(uiState.errorMessage)
                uiState.isLoading -> CircularProgressIndicator(Modifier.padding(horizontal = 20.dp))
                uiState.tags.isEmpty() && uiState.history.isEmpty() -> Hint("태그를 입력하면 그 태그가 달린 글을 찾습니다.")
                uiState.tags.isEmpty() -> {
                    Hint("최근 검색")
                    uiState.history.forEach { query ->
                        Text(
                            text = query.split(',').joinToString("  ") { "#$it" },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onEvent(SearchEvent.HistoryPicked(query)) }
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                uiState.results.isEmpty() -> Hint("해당하는 글이 없어요.")
                else -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                        items(uiState.results, key = { it.id }) { post ->
                            PostCard(
                                post = post,
                                onOpenPost = { onEvent(SearchEvent.OpenPost(post.id)) },
                                onOpenAuthor = { onEvent(SearchEvent.OpenAuthor(post.author.id)) },
                                onLike = { onEvent(SearchEvent.Like(post.id)) },
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
