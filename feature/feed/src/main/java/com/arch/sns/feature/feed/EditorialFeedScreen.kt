package com.arch.sns.feature.feed

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import com.arch.sns.feature.feed.R
import com.arch.sns.core.designsystem.AssetIcon
import com.arch.sns.core.designsystem.Powder
import com.arch.sns.core.designsystem.EditorialHeader
import com.arch.sns.core.designsystem.EditorialInk
import com.arch.sns.core.designsystem.EditorialInkSoft
import com.arch.sns.core.designsystem.EditorialLine
import com.arch.sns.core.designsystem.EditorialLineSoft
import com.arch.sns.core.designsystem.EditorialMute
import com.arch.sns.core.designsystem.EditorialPaper
import com.arch.sns.core.designsystem.EditorialTerracotta
import com.arch.sns.core.designsystem.FramedImage
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.designsystem.ProvideEditorialImages

private enum class MagazineTab(val label: String) {
    Feed("피드"),
    Search("검색"),
    Mine("마이"),
}

private data class ArticleActions(
    val id: String,
    val title: String,
    val baseLikes: Int,
    val comments: Int,
    val shares: Int,
)

@Composable
fun EditorialFeedScreen(
    onCompose: () -> Unit,
    onSearch: () -> Unit,
    onProfile: () -> Unit,
    onOpenTimeline: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val page = remember { runCatching { FeedJson.load(context.assets) }.getOrNull() }
    if (page == null) {
        Box(modifier.fillMaxSize().background(EditorialPaper), contentAlignment = Alignment.Center) {
            Text("피드를 불러오지 못했어요.", color = EditorialInk)
        }
        return
    }
    var following by remember { mutableStateOf(page.authors.associate { it.id to it.following }) }
    var liked by remember { mutableStateOf(setOf<String>()) }
    var saved by remember { mutableStateOf(setOf<String>()) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var commentFor by remember { mutableStateOf<CommentSnippet?>(null) }

    ProvideEditorialImages {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(EditorialPaper),
        ) {
            Masthead(onCompose = onCompose, onOpenTimeline = onOpenTimeline)
            Box(Modifier.weight(1f)) {
                FeedColumn(
                        page = page,
                        following = following,
                        liked = liked,
                        saved = saved,
                        menuFor = menuFor,
                        onFollow = { id ->
                            following = following.toMutableMap().also { it[id] = it[id] != true }
                        },
                        onLike = { id ->
                            liked = if (id in liked) liked - id else liked + id
                        },
                        onSave = { id ->
                            saved = if (id in saved) saved - id else saved + id
                        },
                        onMenu = { menuFor = it },
                        onDismissMenu = { menuFor = null },
                        onComment = { commentFor = it },
                        onShare = { title ->
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, title)
                            }
                            context.startActivity(Intent.createChooser(send, "공유"))
                        },
                        onCompose = onCompose,
                    )
                commentFor?.let { snippet ->
                    CommentSheet(snippet = snippet, onDismiss = { commentFor = null })
                }
            }
            MagazineBar(
                selected = MagazineTab.Feed,
                onSelect = { next ->
                    when (next) {
                        MagazineTab.Search -> onSearch()
                        MagazineTab.Mine -> onProfile()
                        MagazineTab.Feed -> Unit
                    }
                },
                onCompose = onCompose,
            )
        }
    }
}

@Composable
private fun Masthead(onCompose: () -> Unit, onOpenTimeline: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(EditorialHeader)
            .statusBarsPadding()
            .height(64.dp)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        HeaderButton(onClick = onCompose, description = "새 기록") {
            AssetIcon("ic_add.svg", 12.833.dp, 12.833.dp, contentDescription = null)
        }
        Image(
            painter = painterResource(R.drawable.logo_mark),
            contentDescription = "로고",
            modifier = Modifier.size(64.dp),
        )
        HeaderButton(onClick = onOpenTimeline, description = "글 목록") {
            AssetIcon("ic_bell.svg", 13.333.dp, 16.667.dp, contentDescription = null)
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Powder.surfaceContainerHigh.copy(alpha = 0.7f)))
}

@Composable
private fun HeaderButton(
    onClick: () -> Unit,
    description: String,
    icon: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        icon()
    }
    // description is announced through the icon's own content description when present.
    if (description.isEmpty()) return
}

@Composable
private fun FeedColumn(
    page: FeedPage,
    following: Map<String, Boolean>,
    liked: Set<String>,
    saved: Set<String>,
    menuFor: String?,
    onFollow: (String) -> Unit,
    onLike: (String) -> Unit,
    onSave: (String) -> Unit,
    onMenu: (String) -> Unit,
    onDismissMenu: () -> Unit,
    onComment: (CommentSnippet) -> Unit,
    onShare: (String) -> Unit,
    onCompose: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        StoryStrip(label = page.storyLabel, stories = page.stories, onCompose = onCompose)
        page.articles.forEach { article ->
            val author = page.authors.first { it.id == article.authorId }.toBlock()
            val title = article.headline()
            ArticleBlock(
                author = author,
                following = following.getValue(author.id),
                actions = ArticleActions(article.id, title, article.likes, article.comments, article.shares),
                liked = article.id in liked,
                saved = article.id in saved,
                menuOpen = menuFor == article.id,
                proof = ProofLine(article.proof.handles, article.proof.middle, article.proof.count, article.proof.ending),
                comment = CommentSnippet(article.comment.handle, article.comment.body, article.comment.more),
                showTopRule = article.showDivider,
                onFollow = { onFollow(author.id) },
                onLike = { onLike(article.id) },
                onSave = { onSave(article.id) },
                onMenu = { onMenu(article.id) },
                onDismissMenu = onDismissMenu,
                onComment = onComment,
                onShare = { onShare(title) },
            ) {
                when (article.layout) {
                    "wine" -> article.wine?.let { WineArticle(it) }
                    "object" -> article.objet?.let { ObjectArticle(it) }
                    "ritual" -> article.ritual?.let { RitualArticle(it) }
                }
            }
        }
    }
}

@Composable
private fun StoryStrip(label: String, stories: List<FeedStory>, onCompose: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(width = 0.dp, color = Color.Transparent)
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 17.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            color = EditorialInkSoft,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 15.sp,
            letterSpacing = 0.6.sp,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            stories.forEach { story ->
                StoryItem(story = story.toArchive(), onClick = { if (story.mine) onCompose() })
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(EditorialLineSoft))
}

@Composable
private fun StoryItem(story: StoryArchive, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(72.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(contentAlignment = Alignment.BottomEnd) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .border(
                        width = if (story.mine) 2.dp else 1.dp,
                        color = if (story.mine) EditorialTerracotta else EditorialLine,
                        shape = CircleShape,
                    )
                    .padding(if (story.mine) 4.dp else 3.dp)
                    .clip(CircleShape)
                    .background(Powder.surfaceContainerLowest),
            ) {
                FramedImage(resId = story.image, frame = story.frame, modifier = Modifier.fillMaxSize())
            }
            if (story.mine) {
                Box(
                    modifier = Modifier
                        .size(width = 14.dp, height = 16.dp)
                        .border(2.dp, EditorialPaper, CircleShape)
                        .background(EditorialTerracotta, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = "+", color = EditorialPaper, fontSize = 8.sp, lineHeight = 12.sp)
                }
            }
        }
        Text(
            text = story.label,
            color = EditorialInk,
            fontWeight = if (story.serifLabel) FontWeight.Normal else FontWeight.Medium,
            fontFamily = if (story.serifLabel) SerifFamily else null,
            fontStyle = if (story.serifLabel) FontStyle.Italic else FontStyle.Normal,
            fontSize = 11.sp,
            lineHeight = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ArticleBlock(
    author: AuthorBlock,
    following: Boolean,
    actions: ArticleActions,
    liked: Boolean,
    saved: Boolean,
    menuOpen: Boolean,
    proof: ProofLine,
    comment: CommentSnippet,
    showTopRule: Boolean,
    onFollow: () -> Unit,
    onLike: () -> Unit,
    onSave: () -> Unit,
    onMenu: () -> Unit,
    onDismissMenu: () -> Unit,
    onComment: (CommentSnippet) -> Unit,
    onShare: () -> Unit,
    body: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (showTopRule) {
                    Modifier.padding(top = 1.dp)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        if (showTopRule) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 32.dp)
                    .height(1.dp)
                    .background(Powder.surfaceContainerHigh.copy(alpha = 0.8f)),
            )
        }
        Box {
            AuthorHeader(
                author = author,
                following = following,
                onFollow = onFollow,
                onMore = onMenu,
            )
            DropdownMenu(expanded = menuOpen, onDismissRequest = onDismissMenu) {
                DropdownMenuItem(text = { Text("공유하기") }, onClick = { onDismissMenu(); onShare() })
            }
        }
        body()
        ActionBar(
            counts = Counts(
                likes = actions.baseLikes + if (liked) 1 else 0,
                comments = actions.comments,
                shares = actions.shares,
            ),
            liked = liked,
            saved = saved,
            onLike = onLike,
            onComment = { onComment(comment) },
            onShare = onShare,
            onBookmark = onSave,
            onCollect = onShare,
        )
        SocialFooter(proof = proof, comment = comment, onMore = { onComment(comment) })
    }
}

@Composable
private fun CommentSheet(snippet: CommentSnippet, onDismiss: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Powder.onSurface.copy(alpha = 0.4f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(EditorialPaper)
                .clickable(onClick = {})
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = snippet.handle, color = EditorialInk, fontFamily = SerifFamily, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Medium)
            Text(text = snippet.body, color = EditorialInkSoft, fontSize = 14.sp, lineHeight = 22.sp)
            Text(text = "닫기", color = EditorialMute, modifier = Modifier.clickable(onClick = onDismiss))
        }
    }
}

@Composable
private fun MagazineBar(
    selected: MagazineTab,
    onSelect: (MagazineTab) -> Unit,
    onCompose: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(EditorialHeader)
            .navigationBarsPadding(),
    ) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Powder.surfaceContainerHigh.copy(alpha = 0.8f)))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            BarItem(MagazineTab.Feed, selected, "ic_nav_feed.svg", 15.75.dp, 14.dp, onSelect)
            BarItem(MagazineTab.Search, selected, "ic_nav_explore.svg", 17.5.dp, 17.5.dp, onSelect)
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(EditorialInk, CircleShape)
                    .clickable(onClick = onCompose),
                contentAlignment = Alignment.Center,
            ) {
                AssetIcon("ic_nav_add.svg", 12.833.dp, 12.833.dp, contentDescription = "기록 작성")
            }
            BarItem(MagazineTab.Mine, selected, "ic_nav_profile.svg", 14.dp, 14.dp, onSelect)
        }
    }
}

private fun FeedAuthor.toBlock() = AuthorBlock(
    id = id,
    handle = handle,
    role = role,
    time = time,
    avatar = feedImage(avatar),
    frame = authorFrame(id),
    following = following,
)

private fun FeedStory.toArchive() = StoryArchive(
    id = id,
    label = label,
    image = feedImage(image),
    frame = storyFrame(id),
    mine = mine,
    serifLabel = serif,
)

private fun FeedArticle.headline(): String = wine?.title ?: objet?.title ?: ritual?.title.orEmpty()

@Composable
private fun BarItem(
    tab: MagazineTab,
    selected: MagazineTab,
    icon: String,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    onSelect: (MagazineTab) -> Unit,
) {
    val active = tab == selected
    Column(
        modifier = Modifier
            .width(50.dp)
            .clickable { onSelect(tab) },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        AssetIcon(
            name = icon,
            width = width,
            height = height,
            contentDescription = null,
            tint = if (active) EditorialInk else EditorialInkSoft,
        )
        Text(
            text = tab.label,
            color = if (active) EditorialInk else EditorialInkSoft,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 16.5.sp,
            letterSpacing = 0.275.sp,
        )
    }
}
