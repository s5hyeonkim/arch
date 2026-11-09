package com.arch.sns.feature.profile

import com.arch.sns.core.ui.blockFrameRules
import androidx.compose.foundation.background
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.arch.sns.core.designsystem.UserPhoto
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.arch.sns.core.data.CuratorFormStore
import com.arch.sns.core.data.ReportResult
import com.arch.sns.core.data.SocialGraph
import com.arch.sns.core.model.CuratorForm
import com.arch.sns.core.model.ReportTargetKind
import com.arch.sns.core.ui.AppealDialog
import com.arch.sns.core.designsystem.AssetIcon
import com.arch.sns.core.designsystem.ProvideEditorialImages
import com.arch.sns.core.designsystem.ReactionIcon
import com.arch.sns.core.designsystem.ReactionKind
import kotlinx.coroutines.launch
import com.arch.sns.core.designsystem.SerifFamily

private enum class ArchiveView { Grid, Archive, Saved }

@Composable
fun MyProfileRoute(
    graph: SocialGraph,
    onOpenSettings: () -> Unit,
    onOpenEdit: () -> Unit = {},
    onOpenBlocks: () -> Unit,
    onOpenPost: (String, Int) -> Unit,
    onOpenBlock: (String) -> Unit,
    onOpenFollowers: () -> Unit = {},
    onOpenFollowing: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val viewModel = viewModel<MyProfileViewModel>(
        key = graph.currentUserId,
        factory = viewModelFactory {
            initializer {
                MyProfileViewModel(
                    userId = graph.currentUserId,
                    observeProfile = graph.observeProfile,
                    observeBookmarks = graph.observeBookmarks,
                    blocks = graph.blocks,
                )
            }
        },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var appealOpen by remember { mutableStateOf(false) }
    var appealNote by remember { mutableStateOf<String?>(null) }
    EditorialProfileScreen(
        uiState = uiState,
        forms = CuratorFormStore.get(graph.currentUserId).all(),
        viewerId = graph.currentUserId,
        onAppeal = { appealOpen = true },
        appealNote = appealNote,
        onOpenSettings = onOpenSettings,
        onOpenEdit = onOpenEdit,
        onOpenBlocks = onOpenBlocks,
        onOpenPost = onOpenPost,
        onOpenBlock = onOpenBlock,
        onOpenFollowers = onOpenFollowers,
        onOpenFollowing = onOpenFollowing,
        modifier = modifier,
    )
    val shownAppeal = (uiState as? MyProfileUiState.Ready)?.ui?.appealNote ?: appealNote
    if (appealOpen && shownAppeal == null) {
        AppealDialog(
            onDismiss = { appealOpen = false },
            onSubmit = { text ->
                appealOpen = false
                scope.launch {
                    val result = graph.appealReport(ReportTargetKind.User, graph.currentUserId, text)
                    if (result is ReportResult.Ok) appealNote = text
                }
            },
        )
    }
}

@Composable
fun EditorialProfileScreen(
    uiState: MyProfileUiState,
    onAppeal: () -> Unit = {},
    appealNote: String? = null,
    onOpenSettings: () -> Unit = {},
    onOpenEdit: () -> Unit = {},
    onOpenBlocks: () -> Unit = {},
    onOpenPost: (String, Int) -> Unit = { _, _ -> },
    onOpenBlock: (String) -> Unit = {},
    forms: List<CuratorForm> = emptyList(),
    viewerId: String = "",
    onOpenFollowers: () -> Unit = {},
    onOpenFollowing: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    when (uiState) {
        MyProfileUiState.Loading -> {
            Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        is MyProfileUiState.Error -> {
            Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
                Text(uiState.message, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        is MyProfileUiState.Ready -> {
            EditorialProfileContent(
                ui = uiState.ui,
                onAppeal = onAppeal,
                appealNote = uiState.ui.appealNote ?: appealNote,
                onOpenSettings = onOpenSettings,
                onOpenEdit = onOpenEdit,
                onOpenBlocks = onOpenBlocks,
                onOpenPost = onOpenPost,
                onOpenBlock = onOpenBlock,
                forms = forms,
                viewerId = viewerId,
                onOpenFollowers = onOpenFollowers,
                onOpenFollowing = onOpenFollowing,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun EditorialProfileContent(
    ui: MyProfileUi,
    onAppeal: () -> Unit,
    appealNote: String?,
    onOpenSettings: () -> Unit,
    onOpenEdit: () -> Unit,
    onOpenBlocks: () -> Unit,
    onOpenPost: (String, Int) -> Unit,
    onOpenBlock: (String) -> Unit,
    onOpenFollowers: () -> Unit,
    onOpenFollowing: () -> Unit,
    forms: List<CuratorForm>,
    viewerId: String,
    modifier: Modifier = Modifier,
) {
    var searchQuery by remember { mutableStateOf<String?>(null) }
    var view by remember { mutableStateOf(ArchiveView.Grid) }
    val scheme = MaterialTheme.colorScheme
    val source = when (view) {
        ArchiveView.Grid -> ui.posts
        ArchiveView.Archive -> ui.blocks
        ArchiveView.Saved -> ui.saved
    }
    val cards = source
        .mapIndexed { index, card -> card.toShownCard(index, scheme) }

    ProvideEditorialImages {
        Box(modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                ProfileHeading(
                    ui = ui,
                    onSettings = onOpenSettings,
                    onEdit = onOpenEdit,
                    onStat = { label ->
                        when (label) {
                            "게시물" -> view = ArchiveView.Grid
                            "블록" -> onOpenBlocks()
                            "팔로워" -> onOpenFollowers()
                            "팔로잉" -> onOpenFollowing()
                            else -> Unit
                        }
                    },
                )
                if (ui.underReview) {
                    Column(Modifier.padding(horizontal = 20.dp)) {
                        Text("검토 중", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                        if (appealNote == null) {
                            TextButton(onClick = onAppeal) { Text("이의 제기") }
                        } else {
                            Text(
                                text = "이의를 접수했습니다. 7일 안에 답합니다.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
                ArchiveBar(
                    view = view,
                    // 블록 버튼은 토글(2026-11-06): 블록 목록에서 다시 누르면 글 격자로.
                    onView = { next -> view = if (next == view && next == ArchiveView.Archive) ArchiveView.Grid else next },
                    searchQuery = searchQuery,
                    onSearchToggle = { searchQuery = if (searchQuery == null) "" else null },
                    onSearchChange = { searchQuery = it },
                    onSearchClose = { searchQuery = null },
                    searchKeywords = ui.filters.map { it.id }.filter { it != "all" },
                    forms = forms,
                    posts = ui.writtenPosts,
                )
                val query = searchQuery
                if (query != null) {
                    ProfileSearchResults(
                        posts = ui.writtenPosts,
                        forms = forms,
                        query = query,
                        includePrivateAuthorId = viewerId,
                        onOpenPost = onOpenPost,
                        onQueryChange = { searchQuery = it },
                    )
                } else com.arch.sns.core.ui.ArchiveMosaic(
                    cards = cards,
                    emptyLabel = when (view) {
                        ArchiveView.Grid -> "아직 글이 없습니다"
                        ArchiveView.Archive -> "아직 블록이 없습니다"
                        ArchiveView.Saved -> "담은 글이 없습니다"
                    },
                    onOpen = { card ->
                        if (card.isBlock) onOpenBlock(card.id) else onOpenPost(card.id, 0)
                    },
                )
            }
        }
        }
    }
}

@Composable
private fun ProfileHeading(
    ui: MyProfileUi,
    onStat: (String) -> Unit,
    onSettings: () -> Unit = {},
    onEdit: () -> Unit = {},
) {
    val stats = listOf(
        ProfileStat(formatCount(ui.postCount), "게시물"),
        ProfileStat(formatCount(ui.blockCount), "블록"),
        ProfileStat(formatCount(ui.followerCount), "팔로워"),
        ProfileStat(formatCount(ui.followingCount), "팔로잉"),
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(ui.photoPath, ui.displayName)
            // 사진(80×120)과 같은 높이. 예전 96dp는 아이디 줄과 수 칸이 다 들어가지 않아 수 칸이 잘렸다(2026-11-06).
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 120.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
            ) {
                // 아이디 줄(2026-11-06): 아이디를 크게, 같은 줄 오른쪽 끝에 프로필 편집(연필)·설정(톱니).
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "@${ui.handle}",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp,
                        lineHeight = 24.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    androidx.compose.material3.IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                        androidx.compose.material3.Icon(
                            imageVector = androidx.compose.material.icons.Icons.Outlined.Edit,
                            contentDescription = "프로필 편집",
                            tint = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    androidx.compose.material3.IconButton(onClick = onSettings, modifier = Modifier.size(32.dp)) {
                        androidx.compose.material3.Icon(
                            imageVector = androidx.compose.material.icons.Icons.Outlined.Settings,
                            contentDescription = "설정",
                            tint = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(vertical = 12.dp),
                ) {
                    stats.forEach { stat ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onStat(stat.label) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = stat.value,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontFamily = SerifFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 20.sp,
                                lineHeight = 28.sp,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = stat.label,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium,
                                fontSize = 10.sp,
                                lineHeight = 14.sp,
                                letterSpacing = 0.8.sp,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
        if (ui.bio.isNotBlank()) {
            Text(
                text = ui.bio,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                lineHeight = 18.sp,
            )
        }
        FlowRow(
            modifier = Modifier.padding(bottom = 8.dp, end = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ui.tastes.forEach { taste ->
                val (background, ink) = tasteColors(taste.tone)
                Text(
                    text = taste.label,
                    color = ink,
                    fontWeight = FontWeight.Medium,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    letterSpacing = 0.5.sp,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(background)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

private fun formatCount(value: Int): String = when {
    value >= 10_000 -> String.format("%.1fk", value / 1000.0)
    value >= 1000 -> String.format("%.1fk", value / 1000.0)
    else -> value.toString()
}

@Composable
private fun Avatar(photoPath: String, name: String) {
    val shape = RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp, bottomStart = 12.dp, bottomEnd = 12.dp)
    Box {
        Box(
            modifier = Modifier
                .size(width = 80.dp, height = 120.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainer),
        ) {
            if (photoPath.isNotBlank()) {
                UserPhoto(
                    path = photoPath,
                    name = "프로필",
                    modifier = Modifier.fillMaxSize(),
                    shape = shape,
                )
            } else {
                // 사진이 없으면 예시 사진 대신 이름 첫 글자(2026-11-05)
                Text(
                    text = name.take(1),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = com.arch.sns.core.designsystem.SerifFamily,
                    fontSize = 32.sp,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 4.dp, y = 4.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            AssetIcon("profile_ic_badge.svg", 12.833.dp, 12.833.dp, contentDescription = null)
        }
    }
}

/**
 * 목록 위 줄(2026-11-06). 키워드 칩 줄은 없애고, 같은 모양의 기호 버튼 넷을 한 줄에 둔다:
 * 격자(내 글) · 저장(담은 글) · 블록(토글) · 검색. 고른 것은 밑줄. 검색을 누르면 바로 아래에 검색 칸이 열린다.
 */
@Composable
private fun ArchiveBar(
    view: ArchiveView,
    onView: (ArchiveView) -> Unit,
    searchQuery: String?,
    onSearchToggle: () -> Unit,
    onSearchChange: (String) -> Unit,
    onSearchClose: () -> Unit,
    searchKeywords: List<String>,
    forms: List<CuratorForm>,
    posts: List<com.arch.sns.core.model.Post>,
) {
    val searching = searchQuery != null
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ViewButton(selected = !searching && view == ArchiveView.Grid, onClick = { onSearchClose(); onView(ArchiveView.Grid) }) {
                AssetIcon("profile_ic_grid.svg", 13.5.dp, 13.5.dp, contentDescription = "내 글")
            }
            // 순서(2026-11-06): 글 · 저장 · 블록 · 검색. 블록은 폴더 대신 블록 카드 기호.
            ViewButton(selected = !searching && view == ArchiveView.Saved, onClick = { onSearchClose(); onView(ArchiveView.Saved) }) {
                AssetIcon("profile_ic_saved.svg", 11.667.dp, 15.dp, contentDescription = "담은 글")
            }
            ViewButton(selected = !searching && view == ArchiveView.Archive, onClick = { onSearchClose(); onView(ArchiveView.Archive) }) {
                AssetIcon("profile_ic_block.svg", 16.dp, 15.dp, contentDescription = "블록")
            }
            ViewButton(selected = searching, onClick = onSearchToggle) {
                AssetIcon("profile_ic_search.svg", 15.dp, 15.dp, contentDescription = "검색")
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh))
        if (searchQuery != null) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                InlineProfileSearchField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    onClose = onSearchClose,
                )
                ProfileSearchSuggestions(
                    value = searchQuery,
                    keywords = searchKeywords,
                    forms = forms,
                    posts = posts,
                    onValueChange = onSearchChange,
                )
            }
        }
    }
}

@Composable
private fun ViewButton(
    selected: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(56.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.padding(bottom = 8.dp), contentAlignment = Alignment.Center) { icon() }
        Box(
            modifier = Modifier
                .offset(y = 1.dp)
                .width(40.dp)
                .height(2.dp)
                .clip(CircleShape)
                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
        )
    }
}

private fun ArchiveCardModel.toShownCard(index: Int, colors: androidx.compose.material3.ColorScheme): com.arch.sns.core.ui.ArchiveTileCard {
    val (badgeBackground, badgeInk) = badgeColors(tone, colors)
    return com.arch.sns.core.ui.ArchiveTileCard(
        id = id,
        title = title,
        subtitle = subtitle,
        date = date,
        badge = badge,
        badgeBackground = badgeBackground,
        badgeInk = badgeInk,
        photoKey = photoKey,
        blockKeyword = blockKeyword,
        blockTitle = blockTitle,
        archiveNo = archiveNo,
        // 사진이 없으면 글자 타일이라 낮게
        imageHeight = com.arch.sns.core.ui.archiveTileImageHeight(index, !photoKey.isNullOrBlank()),
        topRadius = com.arch.sns.core.ui.archiveTileTopRadius(index),
        liked = liked,
        saved = saved,
        keywords = keywords,
        isBlock = isBlock,
        likeCount = likeCount,
        saveCount = saveCount,
    )
}

@Composable
private fun tasteColors(tone: String): Pair<Color, Color> {
    val colors = MaterialTheme.colorScheme
    return when (tone) {
        "blue" -> colors.secondaryContainer to colors.onSecondaryContainer
        "rose" -> colors.tertiaryFixed to colors.onTertiaryFixed
        "line" -> colors.surfaceContainerHigh to colors.onSurfaceVariant
        else -> colors.surfaceContainer to colors.onSurfaceVariant
    }
}

private fun badgeColors(tone: String, colors: androidx.compose.material3.ColorScheme): Pair<Color, Color> = when (tone) {
    "blue" -> colors.secondaryContainer.copy(alpha = 0.9f) to colors.onSecondaryContainer
    "rose" -> colors.tertiaryFixed.copy(alpha = 0.9f) to colors.onTertiaryFixed
    "stone" -> colors.surfaceContainerHigh.copy(alpha = 0.9f) to colors.onSurfaceVariant
    else -> colors.surfaceContainerLowest.copy(alpha = 0.72f) to colors.onSurface
}

