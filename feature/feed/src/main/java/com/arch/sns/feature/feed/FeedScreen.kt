package com.arch.sns.feature.feed

import androidx.compose.ui.text.withStyle
import kotlinx.coroutines.flow.map
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.launch
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.arch.sns.core.data.PostRead
import com.arch.sns.core.data.SocialGraph
import com.arch.sns.core.data.toDomainBlock
import com.arch.sns.core.data.toNoteFrames
import com.arch.sns.core.designsystem.ProvideEditorialImages
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.designsystem.UserAvatar
import com.arch.sns.core.domain.grammar.Grammar
import com.arch.sns.core.model.NoteFrame
import com.arch.sns.core.model.User
import com.arch.sns.core.model.archiveLabelOf
import com.arch.sns.core.ui.BlockCard
import com.arch.sns.core.ui.UnavailableBlock
import com.arch.sns.core.ui.blockFrameRules
import java.time.Duration
import java.time.Instant

@Composable
fun FeedRoute(
    graph: SocialGraph,
    onCompose: () -> Unit,
    onOpenPost: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    /** 블록 저장 기호: 그 글을 그 장에서 열고 양식 저장 창을 띄운다. */
    onSaveTemplate: (postId: String, frame: Int) -> Unit = { _, _ -> },
    /** 공유 묶음 기록 카드를 누르면: 연결 화면에서 그 기록의 원자 보기. */
    onOpenRecord: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val viewModel = viewModel<FeedViewModel>(
        factory = viewModelFactory {
            initializer {
                FeedViewModel(
                    observeFeedRead = graph.observeFeedRead,
                    observeFollowingIds = graph.observeFollowingIds,
                    toggleLike = graph.toggleLike,
                    toggleBookmark = graph.toggleBookmark,
                    toggleFollow = graph.toggleFollow,
                    sharedCards = sharedRecordCards(graph.graph),
                )
            }
        },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    FeedScreen(
        uiState = uiState,
        meId = graph.currentUserId,
        onCompose = onCompose,
        onOpenPost = onOpenPost,
        onOpenProfile = onOpenProfile,
        onLike = viewModel::like,
        onBookmark = viewModel::bookmark,
        onFollow = viewModel::follow,
        onSaveTemplate = onSaveTemplate,
        onOpenRecord = onOpenRecord,
        modifier = modifier,
    )
}

/** 공유 묶음에 든 남의 기록 → 카드(사람·묶음·한 시간 안으로 모음) + 쓴 사람 아이디. */
private fun sharedRecordCards(repo: com.arch.sns.core.domain.graph.GraphRepository): kotlinx.coroutines.flow.Flow<List<SharedRecordCard>> =
    kotlinx.coroutines.flow.combine(repo.observeShares(), repo.observeShared()) { shares, blocks ->
        com.arch.sns.core.domain.graph.ShareFeed.cards(shares, blocks, repo.myUid, System.currentTimeMillis())
    }.map { cards ->
        val people = runCatching { repo.people(cards.map { it.uid }.toSet()) }.getOrDefault(emptyMap())
        cards.map { SharedRecordCard(it, people[it.uid]?.handle) }
    }

@Composable
fun FeedScreen(
    uiState: FeedUiState,
    meId: String,
    onCompose: () -> Unit,
    onOpenPost: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    onLike: (String) -> Unit,
    onBookmark: (String) -> Unit,
    onFollow: (String) -> Unit,
    onSaveTemplate: (postId: String, frame: Int) -> Unit = { _, _ -> },
    onOpenRecord: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    ProvideEditorialImages {
        when (uiState) {
            FeedUiState.Loading -> {
                Box(
                    modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            is FeedUiState.Error -> {
                Box(
                    modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(uiState.message, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            is FeedUiState.Ready -> {
                Column(
                    modifier = modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .verticalScroll(rememberScrollState()),
                ) {
                    LiveStoryStrip(
                        stories = uiState.stories,
                        onCompose = onCompose,
                        onOpenProfile = onOpenProfile,
                    )
                    // 공유 묶음 기록 카드(2026-11-14): 글 카드 위에, 최근 것 먼저.
                    uiState.shared.forEach { s -> SharedRecordRow(s) { onOpenRecord(s.card.latestId) } }
                    if (uiState.cards.isEmpty() && uiState.shared.isEmpty()) {
                        Text(
                            text = "아직 피드에 글이 없습니다",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 32.dp),
                        )
                    } else {
                        uiState.cards.forEachIndexed { index, card ->
                            val postId = card.read.view.post.id.value
                            // 글 id로 묶어 둔다. 새 글이 맨 위에 끼어들어도 장 넘김 상태가 다른 글로 옮겨 가지 않게.
                            androidx.compose.runtime.key(postId) {
                            LivePostCard(
                                card = card,
                                meId = meId,
                                showTopRule = index > 0,
                                onOpenPost = { onOpenPost(postId) },
                                onOpenProfile = { onOpenProfile(card.read.author.id) },
                                onLike = { onLike(postId) },
                                onBookmark = { onBookmark(postId) },
                                onFollow = { onFollow(card.read.author.id) },
                                onSaveTemplate = { frame -> onSaveTemplate(postId, frame) },
                            )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 공유 묶음 기록 카드(명세 "공유 묶음 · 피드"): `👥 여름휴가 · 2시간` / `@kim님이 3개 기록했어요` / 타이틀 셋까지.
 * 누르면 연결 화면에서 가장 최근 기록의 원자 보기.
 */
@Composable
private fun SharedRecordRow(s: SharedRecordCard, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceVariant.copy(alpha = 0.45f))
            .clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("👥 ${s.card.shareName}", color = colors.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(relativeTime(Instant.ofEpochMilli(s.card.at)), color = colors.onSurfaceVariant, fontSize = 12.sp)
        }
        Text(com.arch.sns.core.domain.graph.ShareFeed.headline(s.card, s.handle), color = colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(com.arch.sns.core.domain.graph.ShareFeed.summary(s.card), color = colors.onSurfaceVariant, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun LiveStoryStrip(
    stories: List<FollowedStory>,
    onCompose: () -> Unit,
    onOpenProfile: (String) -> Unit,
) {
    // 해당하는 사람이 없으면 줄을 숨긴다(명세 "오늘의 기록").
    if (stories.isEmpty()) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            stories.forEach { story ->
                StoryCell(label = story.user.handle, onClick = { onOpenProfile(story.user.id) }) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                            .padding(4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        UserAvatar(user = story.user, size = 48.dp)
                    }
                }
            }
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    )
}

@Composable
private fun StoryCell(
    label: String,
    onClick: () -> Unit,
    avatar: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(64.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        avatar()
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun LivePostCard(
    card: FeedCard,
    meId: String,
    showTopRule: Boolean,
    onOpenPost: () -> Unit,
    onOpenProfile: () -> Unit,
    onLike: () -> Unit,
    onBookmark: () -> Unit,
    onFollow: () -> Unit,
    onSaveTemplate: (frame: Int) -> Unit,
) {
    val read = card.read
    val post = read.view.post
    // 장 캐러셀과 반응 줄이 같은 "지금 보는 장"을 쓰도록 여기서 만든다.
    val frames = read.coverFrames()
    val pager = androidx.compose.foundation.pager.rememberPagerState { frames.size }
    val pageScope = androidx.compose.runtime.rememberCoroutineScope()
    // 글 하나가 화면 너비 한 칸(2026-11-05): 둥근 카드 대신 흰 바탕을 화면 끝까지 깔고,
    // 글 사이는 바탕색(#FBF9F6) 띠 8dp로 나눈다. 장 캐러셀은 좌우 여백 없이 화면 끝까지,
    // 글자 줄(글쓴이·캡션·표제·반응·댓글)만 좌우 16dp.
    val gutter = Modifier.padding(horizontal = 16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 배치(2026-11-05): 누가 썼는지가 먼저(SNS). 글쓴이 줄 → 장 → 장 줄 → 표제 묶음 → 반응 줄 → 최근 댓글.
        Box(gutter) {
            LiveByline(
                author = read.author,
                publishedAt = post.publishedAt,
                following = card.followingAuthor,
                isMe = read.author.id == meId,
                onOpenProfile = onOpenProfile,
                onFollow = onFollow,
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenPost),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 장은 가로로 넘기는 캐러셀. 첫 장이 표지이고, 사진과 블록이 장 순서대로 섞여 있다.
            if (frames.isNotEmpty()) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // 글마다 한 높이: 사진이 있으면 4:5, 블록만 있으면 가장 긴 블록(앞 세 칸)에 맞춘다.
                    // 장 안 맨 밑 가운데에 페이지 번호
                    Box(Modifier.fillMaxWidth()) {
                        com.arch.sns.core.ui.FrameCarousel(
                            pageCount = frames.size,
                            hasPhoto = frames.any { !it.photoKey.isNullOrBlank() },
                            state = pager,
                            pageSpacing = 8.dp,
                            minBlockHeight = 120.dp,
                        ) { page, fill ->
                            // 장 수가 줄어든 직후(새 글이 끼어들거나 글을 고친 뒤) 옛 쪽을 한 번 더 그릴 수 있다.
                            val frame = frames.getOrNull(page) ?: return@FrameCarousel
                            val photo = frame.photoKey
                            if (!photo.isNullOrBlank()) {
                                FeedPhoto(photo)
                            } else {
                                val block = read.blocks.find { it.id == frame.blockId || it.id == frame.id }
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        // 재는 동안엔 내용 높이, 캐러셀 안에선 장 높이를 채운다(배경이 끝까지)
                                        .fillMaxHeight()
                                        // 화면 끝까지 닿는 장: 흰 종이 + 위아래 얇은 선(볼 수 없는 블록은 옅은 회색).
                                        .background(
                                            block?.takeIf { !it.unavailable }
                                                ?.let { com.arch.sns.core.ui.blockFrameColor(it.keyword) }
                                                ?: MaterialTheme.colorScheme.surfaceContainerLow,
                                        )
                                        .blockFrameRules(),
                                    // 블록은 장 세로 가운데
                                    contentAlignment = Alignment.Center,
                                ) {
                                    when {
                                        block == null -> Unit
                                        block.unavailable -> UnavailableBlock(outlined = false)
                                        // 피드에서도 블록의 모든 칸을 보인다(2026-11-05). 사진이 있는 글(4:5)에서
                                        // 블록이 장보다 길면 장 안에서 스크롤한다. 블록만 있는 글은 가장 긴 블록에 장 높이를 맞춘다.
                                        else -> Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .then(
                                                    if (fill) {
                                                        Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())
                                                    } else {
                                                        Modifier
                                                    },
                                                )
                                                // 장 안 맨 밑 페이지 번호와 겹치지 않게 아래를 비운다
                                                .padding(bottom = if (frames.size > 1) com.arch.sns.core.ui.PAGE_NUMBER_ROOM else 0.dp),
                                        ) {
                                            BlockCard(
                                                keyword = block.keyword,
                                                title = block.title,
                                                fields = block.toDomainBlock().fields,
                                                archive = read.blocks.archiveLabelOf(block),
                                                compact = false,
                                                outlined = false,
                                                author = block.ownerHandle,
                                                origin = block.originHandle,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        com.arch.sns.core.ui.PageNumber(
                            current = pager.currentPage,
                            total = frames.size,
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                    // 캡션: 지금 장 한 줄. 누르면 장 목록이 펼쳐져 그 장으로 바로 간다.
                    com.arch.sns.core.ui.FrameCaption(
                        postId = post.id.value,
                        blocks = read.blocks,
                        frames = frames,
                        selected = pager.currentPage,
                        onSelect = { index -> pageScope.launch { pager.animateScrollToPage(index) } },
                        modifier = gutter,
                    )
                }
            }
        }
        // 표제 묶음: 명조 제목 → 첫 문단(장 아래, 잡지 기사처럼).
        // 제목이 비면 제목 자리를 두지 않고 본문만, 둘 다 비면 묶음 자체를 두지 않는다(2026-11-09).
        if (post.title.isNotBlank() || post.body.isNotBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenPost)
                    .then(gutter),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (post.title.isNotBlank()) {
                    Text(
                        text = post.title,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 24.sp,
                        lineHeight = 32.sp,
                        fontFamily = SerifFamily,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (post.body.isNotBlank()) {
                    Text(
                        text = Grammar.display(post.body),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp,
                        lineHeight = 22.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        // 글 상세와 같은 반응 줄: [댓글 · 수]   [♡][저장][블록 저장]
        val shownBlock = frames.getOrNull(pager.currentPage)
            ?.let { frame -> read.blocks.find { it.id == frame.blockId || it.id == frame.id } }
            ?.takeIf { !it.unavailable }
        com.arch.sns.core.ui.PostReactions(
            commentCount = read.view.commentCount,
            liked = read.view.likedByMe,
            saved = read.view.bookmarkedByMe,
            onComment = onOpenPost,
            onLike = onLike,
            onSave = onBookmark,
            onSaveTemplate = shownBlock?.let { { onSaveTemplate(pager.currentPage) } },
            modifier = gutter,
        )
        // 반응 줄 아래: 가장 최근 댓글 한 줄(글에 저장된 lastComment). 없으면 "첫 댓글을 달아주세요".
        Box(gutter) {
            LatestCommentLine(
                comment = read.lastComment,
                count = read.view.commentCount,
                onOpen = onOpenPost,
            )
        }
    }
}

@Composable
private fun LatestCommentLine(
    comment: com.arch.sns.core.model.CommentPreview?,
    count: Int,
    onOpen: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(top = 2.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (comment == null && count == 0) {
            Text(
                text = "첫 댓글을 달아주세요",
                color = colors.outline,
                fontSize = 13.sp,
            )
        } else if (comment != null) {
            Text(
                text = androidx.compose.ui.text.buildAnnotatedString {
                    withStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.SemiBold, color = colors.onSurface)) {
                        append(comment.authorHandle)
                    }
                    append("  ")
                    append(comment.body)
                },
                color = colors.onSurfaceVariant,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // 댓글이 둘 이상이거나, 최근 댓글 줄을 숨겼으면(차단·신고) "모두 보기"만
        if (count > 1 || (comment == null && count > 0)) {
            run {
                Text(
                    text = "댓글 ${count}개 모두 보기",
                    color = colors.outline,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

/**
 * 카드 맨 위 글쓴이 줄(2026-11-05): `BY [얼굴] handle · 3분 전 ……… 팔로우+`.
 * SNS라 누가 썼는지가 먼저 보이게 한다. 왼쪽에 글쓴이, 오른쪽 끝에 팔로우.
 */
@Composable
private fun LiveByline(
    author: User,
    publishedAt: Instant,
    following: Boolean,
    isMe: Boolean,
    onOpenProfile: () -> Unit,
    onFollow: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onOpenProfile),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 글쓴이 줄(2026-11-05): 프로필 사진 옆에 아이디, 그 뒤에 시각. `BY`는 쓰지 않는다
            // (`BY 핸들`은 장 안 블록 머리의 원작자 표시).
            UserAvatar(user = author, size = 28.dp)
            Text(
                text = author.handle,
                color = colors.onSurface,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Text(
                text = "· ${relativeTime(publishedAt)}",
                color = colors.outline,
                fontSize = 11.sp,
                maxLines = 1,
            )
        }
        if (!isMe) {
            Text(
                text = if (following) "팔로잉" else "팔로우+",
                color = if (following) colors.onSurfaceVariant else colors.onSurface,
                fontWeight = if (following) FontWeight.Medium else FontWeight.Normal,
                fontSize = 11.sp,
                modifier = Modifier
                    .border(1.dp, if (following) colors.surfaceContainerHigh else colors.onSurface, CircleShape)
                    .clip(CircleShape)
                    .clickable(onClick = onFollow)
                    .padding(horizontal = 11.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun FeedPhoto(photoKey: String) {
    val res = feedPhoto(photoKey)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(4f / 5f)
            .clip(RoundedCornerShape(2.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer),
        contentAlignment = Alignment.Center,
    ) {
        if (res != null) {
            Image(
                painter = painterResource(res),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            // 견본 사진이 아니면 Storage에 올린 사진.
            com.arch.sns.core.ui.RemoteImage(photoKey, Modifier.fillMaxSize(), thumb = true)
        }
    }
}

/** 피드 캐러셀의 장들. 글의 장 순서 그대로(첫 장이 표지). */
private fun PostRead.coverFrames(): List<NoteFrame> {
    val frames = view.post.frames.toNoteFrames()
    return frames.ifEmpty { blocks.map { NoteFrame(id = it.id, blockId = it.id) } }
}

private fun feedPhoto(key: String): Int? = when (key.removePrefix("story_")) {
    "wine" -> R.drawable.story_wine
    "atelier" -> R.drawable.story_atelier
    "ritual" -> R.drawable.story_ritual
    else -> null
}

private fun relativeTime(at: Instant, now: Instant = Instant.now()): String {
    val minutes = Duration.between(at, now).toMinutes().coerceAtLeast(0)
    return when {
        minutes < 1 -> "방금"
        minutes < 60 -> "${minutes}분"
        minutes < 60 * 24 -> "${minutes / 60}시간"
        else -> "${minutes / (60 * 24)}일"
    }
}
