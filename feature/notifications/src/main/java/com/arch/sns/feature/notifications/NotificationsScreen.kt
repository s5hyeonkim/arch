package com.arch.sns.feature.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.arch.sns.core.data.MarkNotificationReadUseCase
import com.arch.sns.core.data.ObserveNotificationsUseCase
import com.arch.sns.core.data.SocialGraph
import com.arch.sns.core.designsystem.LocalArchSpacing
import com.arch.sns.core.designsystem.toRelativeLabel
import com.arch.sns.core.model.AppNotification
import com.arch.sns.core.model.NotificationKind
import java.time.Instant
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class NotificationsViewModel(
    observeNotifications: ObserveNotificationsUseCase,
    private val markRead: MarkNotificationReadUseCase,
) : ViewModel() {
    val notifications: StateFlow<List<AppNotification>> = observeNotifications()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun markRead(id: String) {
        viewModelScope.launch { markRead(id) }
    }
}

@Composable
fun NotificationsRoute(
    graph: SocialGraph,
    onBack: () -> Unit,
    onOpenPost: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = viewModel<NotificationsViewModel>(
        factory = viewModelFactory {
            initializer {
                NotificationsViewModel(
                    observeNotifications = graph.observeNotifications,
                    markRead = graph.markNotificationRead,
                )
            }
        },
    )
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    NotificationsScreen(
        notifications = notifications,
        onBack = onBack,
        onOpen = { item ->
            viewModel.markRead(item.id)
            item.postId?.let(onOpenPost) ?: item.userId?.let(onOpenProfile)
        },
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    notifications: List<AppNotification>,
    onBack: () -> Unit,
    onOpen: (AppNotification) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val space = LocalArchSpacing.current
    Scaffold(
        modifier = modifier,
        containerColor = colors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("알림") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(colors.background),
        ) {
            if (notifications.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "아직 알림이 없습니다",
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = space.margin, vertical = space.sm),
                    verticalArrangement = Arrangement.spacedBy(space.sm),
                ) {
                    items(notifications, key = { it.id }) { item ->
                        NotificationRow(
                            item = item,
                            onClick = { onOpen(item) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationRow(
    item: AppNotification,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val space = LocalArchSpacing.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = space.sm),
        horizontalArrangement = Arrangement.spacedBy(space.md),
        verticalAlignment = Alignment.Top,
    ) {
        androidx.compose.foundation.layout.Spacer(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (item.read) colors.surfaceContainerHigh else colors.primary)
                .align(Alignment.CenterVertically),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = item.title,
                color = colors.onSurface,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (item.read) FontWeight.Normal else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.body,
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.createdAt.toRelativeLabel(),
                color = colors.outline,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

/** 저장소 연결 전 미리보기용 샘플. */
fun sampleNotifications(now: Instant = Instant.now()): List<AppNotification> = listOf(
    AppNotification(
        id = "n1",
        kind = NotificationKind.Follow,
        title = "새 팔로우",
        body = "curator_a님이 회원님을 팔로우했습니다",
        createdAt = now.minusSeconds(3600),
        userId = "curator_a",
    ),
    AppNotification(
        id = "n2",
        kind = NotificationKind.Like,
        title = "좋아요",
        body = "curator_b님 외 2명이 회원님의 글을 좋아합니다",
        createdAt = now.minusSeconds(7200),
        read = true,
        postId = "p1",
    ),
    AppNotification(
        id = "n3",
        kind = NotificationKind.BlockLink,
        title = "블록 링크",
        body = "curator_c님이 @시음 글렌그란트를 링크했습니다",
        createdAt = now.minusSeconds(86_400),
        postId = "p2",
    ),
)
