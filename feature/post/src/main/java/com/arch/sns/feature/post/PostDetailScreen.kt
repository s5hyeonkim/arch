package com.arch.sns.feature.post

import com.arch.sns.core.ui.PostFrameRow
import com.arch.sns.core.designsystem.Powder
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.catch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.arch.sns.core.data.SocialGraph
import com.arch.sns.core.designsystem.LocalArchSpacing
import com.arch.sns.core.designsystem.ReactionIcon
import com.arch.sns.core.designsystem.ReactionKind
import com.arch.sns.core.designsystem.UserAvatar
import com.arch.sns.core.designsystem.toRelativeLabel
import com.arch.sns.core.domain.grammar.Grammar
import com.arch.sns.core.model.Comment
import com.arch.sns.core.model.Post
import com.arch.sns.core.model.archiveLabelOf
import com.arch.sns.core.model.ReportTargetKind
import com.arch.sns.core.ui.AppealDialog
import com.arch.sns.core.ui.FrameStage
import com.arch.sns.core.ui.ReportDialog
import com.arch.sns.core.ui.FrameStrip

@Composable
fun PostDetailRoute(
    postId: String,
    graph: SocialGraph,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onEdit: (String) -> Unit = {},
    initialFrame: Int = 0,
    /** 피드의 블록 저장 기호로 왔으면, 글이 열리자마자 그 장 블록의 양식 저장 창을 띄운다. */
    openSaveTemplate: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val viewModel = viewModel<PostDetailViewModel>(
        key = "$postId:$initialFrame",
        factory = viewModelFactory {
            initializer {
                PostDetailViewModel(
                    postId = postId,
                    observePostRead = graph.observePostRead,
                    observeComments = graph.observeComments,
                    toggleLike = graph.toggleLike,
                    toggleBookmark = graph.toggleBookmark,
                    addComment = graph.addComment,
                    deletePost = graph.deletePost,
                    reportContent = graph.reportContent,
                    appealReport = graph.appealReport,
                    initialFrame = initialFrame,
                    ownerId = graph.currentUserId,
                )
            }
        },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(uiState) {
        if (uiState is PostDetailUiState.Deleted) onBack()
    }
    var askedSaveTemplate by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(uiState, openSaveTemplate) {
        val ready = uiState as? PostDetailUiState.Ready ?: return@LaunchedEffect
        if (!openSaveTemplate || askedSaveTemplate) return@LaunchedEffect
        askedSaveTemplate = true
        val frame = ready.post.displayFrames().getOrNull(initialFrame) ?: return@LaunchedEffect
        val block = ready.post.blockFor(frame)?.takeIf { !it.unavailable } ?: return@LaunchedEffect
        viewModel.onEvent(PostDetailEvent.OpenSaveTemplate(block.id))
    }
    // 작성자 팔로우(피드 카드와 같은 토글). 읽기에 실패하면 팔로우 안 한 것으로.
    val followingIds by remember(graph) {
        graph.observeFollowingIds().catch { emit(emptySet()) }
    }.collectAsState(initial = emptySet())
    val followScope = rememberCoroutineScope()
    PostDetailScreen(
        uiState = uiState,
        currentUserId = graph.currentUserId,
        followingIds = followingIds,
        onToggleFollow = { id -> followScope.launch { runCatching { graph.toggleFollow(id) } } },
        onEvent = { event ->
            when (event) {
                PostDetailEvent.Back -> onBack()
                is PostDetailEvent.OpenAuthor -> onOpenProfile(event.userId)
                PostDetailEvent.Edit -> onEdit(postId)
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
    currentUserId: String = "",
    followingIds: Set<String> = emptySet(),
    onToggleFollow: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val ready = uiState as? PostDetailUiState.Ready
    val canManage = ready?.post?.author?.id == currentUserId
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        // 상단 바 없이, 맨 위 프로필 줄에 뒤로 · 작성자 · ⋯를 둔다(2026-11-04).
        Column(Modifier.fillMaxSize().padding(padding).statusBarsPadding()) {
            PostDetailBar(
                post = ready?.post,
                canManage = canManage,
                menuOpen = ready?.menuOpen == true,
                onEvent = onEvent,
                following = ready?.post?.author?.id in followingIds,
                onToggleFollow = { ready?.post?.author?.id?.let(onToggleFollow) },
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (uiState) {
                    PostDetailUiState.Reported -> {
                        Box(
                            Modifier.fillMaxSize().padding(padding),
                            contentAlignment = Alignment.Center,
                        ) { Text("신고했습니다. 이 글은 더 이상 보이지 않습니다.") }
                    }
                    PostDetailUiState.Loading, PostDetailUiState.Deleted -> {
                        Box(
                            Modifier.fillMaxSize().padding(padding),
                            contentAlignment = Alignment.Center,
                        ) { CircularProgressIndicator() }
                    }
                    PostDetailUiState.Missing -> {
                        Box(
                            Modifier.fillMaxSize().padding(padding),
                            contentAlignment = Alignment.Center,
                        ) { Text("글을 찾을 수 없어요.") }
                    }
                    is PostDetailUiState.Error -> {
                        Box(
                            Modifier.fillMaxSize().padding(padding),
                            contentAlignment = Alignment.Center,
                        ) { Text(uiState.message) }
                    }
                    is PostDetailUiState.Ready -> {
                        val post = uiState.post
                        val frames = post.displayFrames()
                        val chips = post.frameChips()
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(padding),
                        ) {
                            LazyColumn(modifier = Modifier.weight(1f)) {
                                if (post.underReview) {
                                    item {
                                        ReviewBanner(
                                            appealNote = post.appealNote,
                                            onAppeal = { onEvent(PostDetailEvent.OpenAppeal(ReportTargetKind.Post, post.id)) },
                                        )
                                    }
                                }
                                if (chips.isNotEmpty()) {
                                    item {
                                        Column(
                                            Modifier.padding(
                                                horizontal = LocalArchSpacing.current.margin,
                                                vertical = LocalArchSpacing.current.sm,
                                            ),
                                            verticalArrangement = Arrangement.spacedBy(LocalArchSpacing.current.sm),
                                        ) {
                                            // 글쓰기와 같은 배치: 장(옆으로 넘김) → 장 줄 → (아래) 본문.
                                            // 장 위의 "@키워드 타이틀" 줄은 없앴다(블록 카드 안에 있음).
                                            PostStage(
                                                post = post,
                                                frames = frames,
                                                selected = uiState.frameIndex,
                                                onSelect = { onEvent(PostDetailEvent.SelectFrame(it)) },
                                            )
                                            // 캡션 한 줄(누르면 장 목록)
                                            com.arch.sns.core.ui.FrameCaption(
                                                post = post,
                                                frames = frames,
                                                selected = uiState.frameIndex,
                                                onSelect = { onEvent(PostDetailEvent.SelectFrame(it)) },
                                            )
                                            val frame = frames.getOrNull(uiState.frameIndex)
                                            if (frame != null) {
                                                val block = post.blockFor(frame)
                                                if (block != null && block.underReview) {
                                                    ReviewBanner(
                                                        appealNote = block.appealNote,
                                                        onAppeal = {
                                                            onEvent(PostDetailEvent.OpenAppeal(ReportTargetKind.Block, block.id))
                                                        },
                                                    )
                                                }
                                                Row {
                                                    if (block != null && !block.unavailable && block.ownerId != currentUserId) {
                                                        TextButton(
                                                            onClick = {
                                                                onEvent(PostDetailEvent.OpenReport(ReportTargetKind.Block, block.id))
                                                            },
                                                        ) { Text("신고") }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                item {
                                    // 지금 보는 장이 볼 수 있는 블록이면 담기 옆에 "양식으로 저장" 기호
                                    val shownBlock = frames.getOrNull(uiState.frameIndex)
                                        ?.let { post.blockFor(it) }
                                        ?.takeIf { !it.unavailable }
                                    PostCopy(
                                        post = post,
                                        onLike = { onEvent(PostDetailEvent.Like) },
                                        onBookmark = { onEvent(PostDetailEvent.Bookmark) },
                                        onSaveTemplate = shownBlock?.let { b -> { onEvent(PostDetailEvent.OpenSaveTemplate(b.id)) } },
                                        onOpenBodyLink = { blockId -> onEvent(PostDetailEvent.OpenBodyLink(blockId)) },
                                    )
                                }
                                item {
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
                                            onLongClick = {
                                                if (comment.author.id == currentUserId && comment.underReview) {
                                                    onEvent(PostDetailEvent.OpenAppeal(ReportTargetKind.Comment, comment.id))
                                                } else if (comment.author.id != currentUserId) {
                                                    onEvent(PostDetailEvent.OpenReport(ReportTargetKind.Comment, comment.id))
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                            CommentComposer(
                                draft = uiState.draft,
                                canSend = uiState.canSend,
                                errorMessage = uiState.errorMessage,
                                onDraft = { onEvent(PostDetailEvent.DraftChanged(it)) },
                                onSend = { onEvent(PostDetailEvent.SendComment) },
                            )
                        }
                        if (uiState.confirmDelete) {
                            AlertDialog(
                                onDismissRequest = {
                                    if (!uiState.deleting) onEvent(PostDetailEvent.CancelDelete)
                                },
                                title = { Text("글을 삭제할까요?") },
                                text = { Text("이 글과 댓글이 사라지고, 이 글에만 있던 기록도 함께 지워질 수 있습니다.") },
                                confirmButton = {
                                    TextButton(
                                        onClick = { onEvent(PostDetailEvent.ConfirmDelete) },
                                        enabled = !uiState.deleting,
                                    ) {
                                        Text(if (uiState.deleting) "삭제 중…" else "삭제")
                                    }
                                },
                                dismissButton = {
                                    TextButton(
                                        onClick = { onEvent(PostDetailEvent.CancelDelete) },
                                        enabled = !uiState.deleting,
                                    ) { Text("취소") }
                                },
                            )
                        }
                        uiState.reportTarget?.let {
                            ReportDialog(
                                onDismiss = { onEvent(PostDetailEvent.DismissReport) },
                                onSubmit = { reason, note -> onEvent(PostDetailEvent.SubmitReport(reason, note)) },
                            )
                        }
                        uiState.appealTarget?.let {
                            AppealDialog(
                                onDismiss = { onEvent(PostDetailEvent.DismissAppeal) },
                                onSubmit = { onEvent(PostDetailEvent.SubmitAppeal(it)) },
                            )
                        }
                        uiState.saveTemplate?.let { sheet ->
                            SaveTemplateSheet(
                                initialKeyword = sheet.keyword,
                                fields = sheet.fields,
                                alreadyExists = sheet.alreadyExists,
                                onDismiss = { onEvent(PostDetailEvent.DismissSaveTemplate) },
                                onSave = { onEvent(PostDetailEvent.SaveTemplateAs(it)) },
                                onAbsorb = { onEvent(PostDetailEvent.AbsorbTemplate(it)) },
                            )
                        }
                        uiState.notice?.let { message ->
                            AlertDialog(
                                onDismissRequest = { onEvent(PostDetailEvent.DismissNotice) },
                                title = { Text(uiState.noticeTitle) },
                                text = { Text(message) },
                                confirmButton = {
                                    TextButton(onClick = { onEvent(PostDetailEvent.DismissNotice) }) {
                                        Text("확인")
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 글 상세 맨 위 줄: [뒤로] [작성자 사진 · 이름 · @아이디 · 시간] [⋯].
 * 상단 바를 없애고 이 줄 하나로 합쳤다. 목록과 함께 스크롤되지 않고 늘 위에 있다.
 * 글을 읽기 전(불러오는 중, 없음)에는 뒤로만 있다.
 */
@Composable
private fun PostDetailBar(
    post: Post?,
    canManage: Boolean,
    menuOpen: Boolean,
    onEvent: (PostDetailEvent) -> Unit,
    following: Boolean = false,
    onToggleFollow: () -> Unit = {},
) {
    val space = LocalArchSpacing.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = space.xs, vertical = space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { onEvent(PostDetailEvent.Back) }) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
        }
        if (post == null) {
            Spacer(Modifier.weight(1f))
            return@Row
        }
        Row(
            Modifier
                .weight(1f)
                .clickable { onEvent(PostDetailEvent.OpenAuthor(post.author.id)) }
                .padding(vertical = space.xs),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UserAvatar(user = post.author)
            Column(Modifier.weight(1f)) {
                Text(post.author.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Text(
                    text = "@${post.author.handle} · ${post.createdAt.toRelativeLabel()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        if (canManage) {
            // 내 글: 연필(수정) · 휴지통(삭제). 삭제는 지금처럼 한 번 더 묻는다.
            IconButton(onClick = { onEvent(PostDetailEvent.Edit) }) {
                Icon(Icons.Filled.Edit, contentDescription = "글 수정")
            }
            IconButton(onClick = { onEvent(PostDetailEvent.AskDelete) }) {
                Icon(Icons.Filled.Delete, contentDescription = "글 삭제")
            }
        } else {
            // 남의 글: 팔로우 토글(피드 카드와 같은 모양) + 신고는 ⋯ 메뉴.
            val colors = MaterialTheme.colorScheme
            Text(
                text = if (following) "팔로잉" else "팔로우+",
                color = if (following) colors.onSurfaceVariant else colors.onSurface,
                fontWeight = if (following) FontWeight.Medium else FontWeight.Normal,
                fontSize = 11.sp,
                modifier = Modifier
                    .padding(start = space.sm)
                    .border(1.dp, if (following) colors.surfaceContainerHigh else colors.onSurface, CircleShape)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleFollow)
                    .padding(horizontal = 11.dp, vertical = 5.dp),
            )
            Box {
                IconButton(onClick = { onEvent(PostDetailEvent.OpenMenu) }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "더보기")
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { onEvent(PostDetailEvent.DismissMenu) },
                ) {
                    DropdownMenuItem(
                        text = { Text("신고") },
                        onClick = { onEvent(PostDetailEvent.OpenReport(ReportTargetKind.Post, post.id)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PostAuthorRow(
    post: Post,
    onOpenAuthor: () -> Unit,
) {
    val space = LocalArchSpacing.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenAuthor)
            .padding(horizontal = space.margin, vertical = space.md),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UserAvatar(user = post.author)
        Column(modifier = Modifier.weight(1f)) {
            Text(post.author.displayName, style = MaterialTheme.typography.titleMedium)
            Text(
                text = "@${post.author.handle} · ${post.createdAt.toRelativeLabel()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PostCopy(
    post: Post,
    onLike: () -> Unit,
    onBookmark: () -> Unit,
    onOpenBodyLink: (String) -> Unit,
    /** 지금 보는 블록의 키·자료형을 내 양식으로. 블록 장이 아니면 null(기호 숨김). */
    onSaveTemplate: (() -> Unit)? = null,
) {
    val space = LocalArchSpacing.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = space.margin, vertical = space.md),
        verticalArrangement = Arrangement.spacedBy(space.sm),
    ) {
        if (post.title.isNotBlank()) {
            Text(post.title, style = MaterialTheme.typography.headlineSmall)
        }
        if (post.body.isNotBlank()) {
            Text(Grammar.display(post.body), style = MaterialTheme.typography.bodyLarge)
        }
        BodyLinks(
            blocks = post.blocks,
            onOpen = { onOpenBodyLink(it.id) },
        )
        // 피드와 같은 반응 줄: [댓글 · 수]   [♡][저장][블록 저장]
        com.arch.sns.core.ui.PostReactions(
            commentCount = post.commentCount,
            liked = post.likedByMe,
            saved = post.bookmarkedByMe,
            onComment = {},
            onLike = onLike,
            onSave = onBookmark,
            onSaveTemplate = onSaveTemplate,
        )
    }
}

@Composable
private fun ReviewBanner(
    appealNote: String?,
    onAppeal: () -> Unit,
) {
    Column(
        Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("검토 중", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
        if (appealNote == null) {
            TextButton(onClick = onAppeal) { Text("이의 제기") }
        } else {
            Text(
                text = "이의를 접수했습니다. 7일 안에 답합니다.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun CommentRow(
    comment: Comment,
    onOpenAuthor: () -> Unit,
    onLongClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onOpenAuthor, onLongClick = onLongClick)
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
            if (comment.underReview) {
                Text(
                    text = "검토 중",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

/**
 * 글 상세 맨 아래 댓글 입력(2026-11-04). 디자인 시스템의 입력칸: 테두리 없이 옅은 바탕의 알약,
 * 흐린 안내 글씨, 누르면 Ice Melt 테두리. 올리기는 알약 안 오른쪽의 먹색 동그라미(쓸 게 없으면 흐림).
 * 키보드가 올라오면 함께 올라간다. 500자에 가까워지면 남은 글자 수를 보인다.
 */
@Composable
private fun CommentComposer(
    draft: String,
    canSend: Boolean,
    errorMessage: String?,
    onDraft: (String) -> Unit,
    onSend: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    val pill = RoundedCornerShape(22.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .imePadding()
            .background(colors.background)
            .drawBehind {
                // 위쪽 머리카락 선으로 본문과 나눈다
                drawLine(colors.onSurface.copy(alpha = 0.08f), Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .clip(pill)
                .background(colors.surfaceContainerLow)
                .border(1.dp, if (focused) Powder.iceMelt else Color.Transparent, pill)
                .padding(start = 16.dp, end = 5.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Box(
                Modifier
                    .weight(1f)
                    .padding(vertical = 7.dp),
            ) {
                if (draft.isEmpty()) {
                    Text("댓글 남기기", color = colors.onSurface.copy(alpha = 0.38f), fontSize = 14.sp, lineHeight = 20.sp)
                }
                BasicTextField(
                    value = draft,
                    onValueChange = { onDraft(it.take(500)) },
                    textStyle = TextStyle(color = colors.onSurface, fontSize = 14.sp, lineHeight = 20.sp),
                    cursorBrush = SolidColor(colors.onSurface),
                    maxLines = 5,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focused = it.isFocused },
                )
            }
            Box(
                Modifier
                    .padding(start = 8.dp)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (canSend) colors.onSurface else colors.onSurface.copy(alpha = 0.12f))
                    .clickable(enabled = canSend, onClickLabel = "댓글 올리기", onClick = onSend),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "댓글 올리기",
                    tint = if (canSend) colors.background else colors.onSurface.copy(alpha = 0.38f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        val left = 500 - draft.length
        if (errorMessage != null || left <= 50) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Text(
                    text = errorMessage.orEmpty(),
                    color = colors.error,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f),
                )
                if (left <= 50) {
                    Text("$left", color = if (left <= 0) colors.error else colors.onSurfaceVariant, fontSize = 11.sp)
                }
            }
        }
    }
}
