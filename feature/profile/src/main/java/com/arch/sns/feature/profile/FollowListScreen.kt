package com.arch.sns.feature.profile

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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.arch.sns.core.data.ObserveFollowersUseCase
import com.arch.sns.core.data.ObserveFollowingUseCase
import com.arch.sns.core.data.SocialGraph
import com.arch.sns.core.data.ToggleFollowUseCase
import com.arch.sns.core.designsystem.UserAvatar
import com.arch.sns.core.model.FollowListEntry
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class FollowListTab { Followers, Following }

sealed interface FollowListUiState {
    data object Loading : FollowListUiState
    data class Ready(
        val followers: List<FollowListEntry>,
        val following: List<FollowListEntry>,
    ) : FollowListUiState
    data class Error(val message: String) : FollowListUiState
}

class FollowListViewModel(
    private val userId: String,
    private val meId: String,
    observeFollowers: ObserveFollowersUseCase,
    observeFollowing: ObserveFollowingUseCase,
    private val toggleFollow: ToggleFollowUseCase,
) : ViewModel() {
    val uiState: StateFlow<FollowListUiState> = combine(
        observeFollowers(userId),
        observeFollowing(userId),
    ) { followers, following ->
        FollowListUiState.Ready(followers = followers, following = following) as FollowListUiState
    }
        .catch { emit(FollowListUiState.Error(it.message ?: "목록을 불러오지 못했어요.")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FollowListUiState.Loading)

    fun toggle(userId: String) {
        if (userId == meId) return
        viewModelScope.launch { runCatching { toggleFollow(userId) } }
    }
}

@Composable
fun FollowListRoute(
    graph: SocialGraph,
    initialTab: FollowListTab,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    userId: String = graph.currentUserId,
    modifier: Modifier = Modifier,
) {
    val viewModel = viewModel<FollowListViewModel>(
        key = "follow-$userId",
        factory = viewModelFactory {
            initializer {
                FollowListViewModel(
                    userId = userId,
                    meId = graph.currentUserId,
                    observeFollowers = graph.observeFollowers,
                    observeFollowing = graph.observeFollowing,
                    toggleFollow = graph.toggleFollow,
                )
            }
        },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    FollowListScreen(
        uiState = uiState,
        meId = graph.currentUserId,
        initialTab = initialTab,
        onBack = onBack,
        onOpenProfile = onOpenProfile,
        onToggleFollow = viewModel::toggle,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FollowListScreen(
    uiState: FollowListUiState,
    meId: String,
    initialTab: FollowListTab,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onToggleFollow: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var tabIndex by remember {
        mutableIntStateOf(if (initialTab == FollowListTab.Following) 1 else 0)
    }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("연결") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            PrimaryTabRow(selectedTabIndex = tabIndex) {
                Tab(
                    selected = tabIndex == 0,
                    onClick = { tabIndex = 0 },
                    text = { Text("팔로워") },
                )
                Tab(
                    selected = tabIndex == 1,
                    onClick = { tabIndex = 1 },
                    text = { Text("팔로잉") },
                )
            }
            when (uiState) {
                FollowListUiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is FollowListUiState.Error -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(uiState.message, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                is FollowListUiState.Ready -> {
                    val entries = if (tabIndex == 0) uiState.followers else uiState.following
                    if (entries.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = if (tabIndex == 0) "아직 팔로워가 없습니다" else "아직 팔로잉이 없습니다",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        LazyColumn(Modifier.fillMaxSize()) {
                            items(entries, key = { it.user.id }) { entry ->
                                FollowRow(
                                    entry = entry,
                                    isMe = entry.user.id == meId,
                                    onOpen = { onOpenProfile(entry.user.id) },
                                    onToggle = { onToggleFollow(entry.user.id) },
                                )
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FollowRow(
    entry: FollowListEntry,
    isMe: Boolean,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UserAvatar(user = entry.user)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = entry.user.displayName.ifBlank { entry.user.handle },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = "@${entry.user.handle}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        when {
            isMe -> Unit
            entry.following -> {
                OutlinedButton(onClick = onToggle) {
                    Text("팔로잉")
                }
            }
            else -> {
                TextButton(onClick = onToggle) {
                    Text("팔로우")
                }
            }
        }
    }
}
