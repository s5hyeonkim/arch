package com.arch.sns.feature.profile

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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.arch.sns.core.model.Profile
import com.arch.sns.core.designsystem.PostCard
import com.arch.sns.core.designsystem.UserAvatar

@Composable
fun ProfileRoute(
    userId: String,
    showBack: Boolean,
    graph: SocialGraph,
    onBack: () -> Unit,
    onOpenPost: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = viewModel<ProfileViewModel>(
        key = userId,
        factory = viewModelFactory {
            initializer {
                ProfileViewModel(
                    userId = userId,
                    observeProfile = graph.observeProfile,
                    toggleFollow = graph.toggleFollow,
                    toggleLike = graph.toggleLike,
                )
            }
        },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ProfileScreen(
        uiState = uiState,
        showBack = showBack,
        onEvent = { event ->
            when (event) {
                ProfileEvent.Back -> onBack()
                is ProfileEvent.OpenPost -> onOpenPost(event.postId)
                is ProfileEvent.OpenAuthor -> onOpenProfile(event.userId)
                else -> viewModel.onEvent(event)
            }
        },
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    uiState: ProfileUiState,
    showBack: Boolean,
    onEvent: (ProfileEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    val name = (uiState as? ProfileUiState.Ready)?.profile?.user?.displayName
                    Text(name ?: "프로필")
                },
                navigationIcon = {
                    if (showBack) {
                        IconButton(onClick = { onEvent(ProfileEvent.Back) }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        val profile = (uiState as? ProfileUiState.Ready)?.profile
        if (profile == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                when (uiState) {
                    ProfileUiState.Loading -> CircularProgressIndicator()
                    is ProfileUiState.Error -> Text(uiState.message)
                    else -> Text("프로필을 찾을 수 없어요.")
                }
            }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            item {
                ProfileHeader(profile = profile, onToggleFollow = { onEvent(ProfileEvent.ToggleFollow) })
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            }
            if (profile.posts.isEmpty()) {
                item {
                    Text(
                        text = "아직 올린 글이 없어요.",
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(profile.posts, key = { it.id }) { post ->
                    PostCard(
                        post = post,
                        onOpenPost = { onEvent(ProfileEvent.OpenPost(post.id)) },
                        onOpenAuthor = { onEvent(ProfileEvent.OpenAuthor(post.author.id)) },
                        onLike = { onEvent(ProfileEvent.Like(post.id)) },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                }
            }
        }
    }
}

@Composable
private fun ProfileHeader(
    profile: Profile,
    onToggleFollow: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        UserAvatar(user = profile.user, size = 72.dp)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text = profile.user.displayName, style = MaterialTheme.typography.headlineSmall)
            Text(
                text = "@${profile.user.handle}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(text = profile.user.bio, style = MaterialTheme.typography.bodyLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(text = "팔로워 ${profile.followerCount}", style = MaterialTheme.typography.titleSmall)
            Text(text = "팔로잉 ${profile.followingCount}", style = MaterialTheme.typography.titleSmall)
            Text(text = "게시물 ${profile.postCount}", style = MaterialTheme.typography.titleSmall)
        }
        if (!profile.isMe) {
            if (profile.following) {
                OutlinedButton(onClick = onToggleFollow) { Text("팔로잉") }
            } else {
                Button(onClick = onToggleFollow) { Text("팔로우") }
            }
        }
    }
}
