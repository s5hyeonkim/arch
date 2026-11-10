package com.arch.sns.feature.profile

import com.arch.sns.core.ui.placeValue
import com.arch.sns.core.ui.blockRefValue
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.arch.sns.core.data.CuratorFormStore
import com.arch.sns.core.data.SocialGraph
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.designsystem.UserAvatar
import com.arch.sns.core.domain.grammar.Grammar
import com.arch.sns.core.domain.model.CurrencyCode
import com.arch.sns.core.domain.model.Field
import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.domain.model.FieldValue
import com.arch.sns.core.domain.rules.ValueResult
import com.arch.sns.core.domain.rules.Values
import com.arch.sns.core.model.CuratorForm
import com.arch.sns.core.model.FieldKind
import com.arch.sns.core.model.FilledField
import com.arch.sns.core.model.NoteBlock
import com.arch.sns.core.model.NoteFrame
import com.arch.sns.core.model.Post
import com.arch.sns.core.model.Profile
import com.arch.sns.core.model.archiveLabelOf
import com.arch.sns.core.model.ReportReason
import com.arch.sns.core.ui.BlockCard
import com.arch.sns.core.ui.ReportDialog
import com.arch.sns.core.ui.UnavailableBlock
import kotlinx.coroutines.launch

@Composable
fun ProfileRoute(
    userId: String,
    showBack: Boolean,
    graph: SocialGraph,
    onBack: () -> Unit,
    onOpenPost: (String, Int) -> Unit,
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
    val scope = rememberCoroutineScope()
    ProfileScreen(
        uiState = uiState,
        showBack = showBack,
        forms = CuratorFormStore.get(graph.currentUserId).all(),
        viewerId = graph.currentUserId,
        onReport = { reason, note ->
            graph.reportContent(com.arch.sns.core.model.ReportTargetKind.User, userId, reason, note)
        },
        onEvent = { event ->
            when (event) {
                ProfileEvent.Back -> onBack()
                ProfileEvent.Block -> {
                    scope.launch {
                        graph.blockUser(userId)
                        onBack()
                    }
                }
                is ProfileEvent.OpenPost -> onOpenPost(event.postId, event.frame)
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
    forms: List<CuratorForm> = emptyList(),
    viewerId: String = "",
    onReport: suspend (ReportReason, String) -> com.arch.sns.core.data.ReportResult = { _, _ ->
        com.arch.sns.core.data.ReportResult.Err("report_failed")
    },
    modifier: Modifier = Modifier,
) {
    var chip by remember { mutableStateOf("all") }
    var searchQuery by remember { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var reportOpen by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val profile = (uiState as? ProfileUiState.Ready)?.profile
    val keywords = remember(profile?.posts) { topProfileKeywords(profile?.posts.orEmpty()) }
    val listed = remember(profile, chip) {
        val posts = profile?.posts.orEmpty()
        if (chip == "all") posts else posts.filter { it.usesKeyword(chip) }
    }

    Box(modifier) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Text(profile?.user?.handle?.let { "@$it" } ?: "프로필")
                },
                navigationIcon = {
                    if (showBack) {
                        IconButton(onClick = { onEvent(ProfileEvent.Back) }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
                        }
                    }
                },
                actions = {
                    if (profile != null && !profile.isMe) {
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "더보기")
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("신고") },
                                    onClick = {
                                        menuOpen = false
                                        reportOpen = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("차단") },
                                    onClick = {
                                        menuOpen = false
                                        onEvent(ProfileEvent.Block)
                                    },
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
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
                OtherProfileHeader(
                    profile = profile,
                    onToggleFollow = { onEvent(ProfileEvent.ToggleFollow) },
                )
            }
            item {
                val query = searchQuery
                if (query != null) {
                    // 검색은 새 화면이 아니라 칩 줄 자리의 칸(2026-11-06)
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        InlineProfileSearchField(
                            value = query,
                            onValueChange = { searchQuery = it },
                            onClose = { searchQuery = null },
                        )
                        ProfileSearchSuggestions(
                            value = query,
                            keywords = keywords.map { it.first },
                            forms = forms,
                            posts = profile.posts,
                            onValueChange = { searchQuery = it },
                        )
                    }
                } else {
                    ProfileKeywordRow(
                        keywords = keywords,
                        selectedId = chip,
                        onSelect = { chip = it },
                        onSearch = {
                            searchQuery = if (chip == "all") "" else "@$chip "
                        },
                    )
                }
            }
            item {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            val query = searchQuery
            if (query != null) {
                item {
                    ProfileSearchResults(
                        posts = profile.posts,
                        forms = forms,
                        query = query,
                        includePrivateAuthorId = if (profile.isMe) viewerId else null,
                        onOpenPost = { id, frame -> onEvent(ProfileEvent.OpenPost(id, frame)) },
                        onQueryChange = { searchQuery = it },
                    )
                }
            } else if (listed.isEmpty()) {
                item {
                    Text(
                        text = if (chip == "all") "아직 공개 글이 없어요." else "이 키워드로 올린 글이 없어요.",
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 28.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(listed, key = { it.id }) { post ->
                    OtherProfilePost(
                        post = post,
                        onOpen = { onEvent(ProfileEvent.OpenPost(post.id, 0)) },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                }
            }
        }
    }
    }
    if (reportOpen) {
        ReportDialog(
            onDismiss = { reportOpen = false },
            onSubmit = { reason, note ->
                reportOpen = false
                scope.launch {
                    when (val result = onReport(reason, note)) {
                        com.arch.sns.core.data.ReportResult.Ok -> {
                            snackbar.showSnackbar("신고했습니다")
                            onEvent(ProfileEvent.Back)
                        }
                        is com.arch.sns.core.data.ReportResult.Err -> snackbar.showSnackbar(
                            when (result.code) {
                                "self" -> "내 프로필은 신고할 수 없습니다"
                                "already_reported" -> "이미 신고한 프로필입니다"
                                "note_required" -> "내용을 입력해 주세요"
                                else -> "신고하지 못했습니다"
                            },
                        )
                    }
                }
            },
        )
    }
}

@Composable
private fun OtherProfileHeader(
    profile: Profile,
    onToggleFollow: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UserAvatar(user = profile.user, size = 72.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = profile.user.displayName.ifBlank { profile.user.handle },
                    fontFamily = SerifFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 22.sp,
                )
                Text(
                    text = "@${profile.user.handle}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
            if (!profile.isMe) {
                Text(
                    text = if (profile.following) "팔로잉" else "팔로우+",
                    color = if (profile.following) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    fontWeight = if (profile.following) FontWeight.Medium else FontWeight.Normal,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .border(
                            1.dp,
                            if (profile.following) {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            CircleShape,
                        )
                        .clickable(onClick = onToggleFollow)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
        if (profile.user.bio.isNotBlank()) {
            Text(
                text = profile.user.bio,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(vertical = 12.dp),
        ) {
            StatCell(formatCount(profile.postCount), "게시물", Modifier.weight(1f))
            StatCell(formatCount(profile.followerCount), "팔로워", Modifier.weight(1f))
            StatCell(formatCount(profile.followingCount), "팔로잉", Modifier.weight(1f))
        }
    }
}

@Composable
private fun StatCell(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            fontFamily = SerifFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 20.sp,
        )
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
        )
    }
}

@Composable
private fun OtherProfilePost(
    post: Post,
    onOpen: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        post.coverFrames().forEach { frame ->
            if (!frame.photoKey.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 5f)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("사진", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                }
            } else {
                val block = post.blocks.find { it.id == frame.blockId || it.id == frame.id }
                if (block != null) {
                    if (block.unavailable) {
                        UnavailableBlock()
                    } else {
                        BlockCard(
                            keyword = block.keyword,
                            title = block.title,
                            fields = block.toDomainFields(),
                            archive = post.blocks.archiveLabelOf(block),
                            compact = true,
                        )
                    }
                }
            }
        }
        val title = post.title.ifBlank { Grammar.display(post.body).take(40) }
        if (title.isNotBlank()) {
            Text(
                text = title,
                fontFamily = SerifFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 18.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (post.body.isNotBlank() && post.title.isNotBlank()) {
            Text(
                text = Grammar.display(post.body),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = "${post.likeCount} 좋아요 · ${post.commentCount} 댓글",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
        )
    }
}

private fun Post.coverFrames(): List<NoteFrame> =
    (frames.ifEmpty { blocks.map { NoteFrame(id = it.id, blockId = it.id) } }).take(1)

private fun formatCount(value: Int): String = when {
    value >= 1000 -> String.format("%.1fk", value / 1000.0)
    else -> value.toString()
}

private fun NoteBlock.toDomainFields(): List<Field> =
    fields.mapNotNull { it.toDomainField() }

private fun FilledField.toDomainField(): Field? {
    val type = form.kind.toFieldType(
        scoreMax = form.scoreMax,
        unit = form.unit,
        rows = form.rows,
        cols = form.cols,
    ) ?: return null
    val parsed = Values.parse(type, value)
    val fieldValue = when (parsed) {
        is ValueResult.Ok -> parsed.value
        is ValueResult.Error -> if (value.isBlank()) FieldValue.Empty else FieldValue.Text(value)
    }
    // 장소는 고른 장소(주소·동네·카카오 id)를 붙인다.
    val withPlace = when (fieldValue) {
        is FieldValue.Place -> placeValue() ?: fieldValue
        // 블록 자료형은 가리킨 블록(id)을 붙인다.
        is FieldValue.BlockRef -> blockRefValue() ?: fieldValue
        else -> fieldValue
    }
    return Field(form.key, type, withPlace)
}

private fun FieldKind.toFieldType(
    scoreMax: Int?,
    unit: String?,
    rows: Int?,
    cols: Int?,
): FieldType? = when (this) {
    FieldKind.Text -> FieldType.Text
    FieldKind.Link -> FieldType.Link
    FieldKind.List -> FieldType.Items
    FieldKind.Percent -> FieldType.Percent
    FieldKind.Number -> FieldType.Number
    FieldKind.Score -> FieldType.Score(scoreMax ?: 5)
    FieldKind.Currency -> FieldType.Currency(CurrencyCode.fromLabel(unit.orEmpty()) ?: CurrencyCode.KRW)
    FieldKind.Table -> {
        val r = rows ?: 2
        val c = cols ?: 2
        if (r >= 2 && c >= 2 && (r == 2 || c == 2)) FieldType.Table(r, c) else FieldType.Table(2, 2)
    }
    FieldKind.Place -> FieldType.Place
    FieldKind.BlockRef -> FieldType.BlockRef
    FieldKind.Date -> FieldType.Date
}
