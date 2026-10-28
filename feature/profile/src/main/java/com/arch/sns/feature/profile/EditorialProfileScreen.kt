package com.arch.sns.feature.profile

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import com.arch.sns.core.designsystem.AssetIcon
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.designsystem.Powder
import com.arch.sns.core.designsystem.ProvideEditorialImages

private val Paper = Powder.background
private val Ink = Powder.onSurface
private val Stone = Powder.onSurfaceVariant
private val Field = Powder.surfaceContainer
private val Mist = Powder.surfaceContainerLow
private val Line = Powder.surfaceContainerHigh
private val LineSoft = Powder.surfaceContainerHighest
private val HeaderLine = Powder.surfaceContainerHigh.copy(alpha = 0.7f)
private val ChipBlue = Powder.secondaryContainer
private val ChipBlueInk = Powder.onSecondaryContainer
private val ChipRose = Powder.tertiaryFixed
private val ChipRoseInk = Powder.onTertiaryFixed
private val White = Powder.surfaceContainerLowest

private enum class ArchiveView { Grid, Archive, Saved }

private data class ShownCard(
    val title: String,
    val subtitle: String,
    val date: String,
    val badge: String,
    val badgeBackground: Color,
    val badgeInk: Color,
    val image: Int,
    val imageHeight: Dp,
    val topRadius: Dp,
    val saved: Boolean,
    val keywords: List<String>,
)

private val mosaic = listOf(
    224 to 28,
    210 to 12,
    168 to 12,
    224 to 28,
    210 to 12,
    224 to 28,
)

@Composable
fun EditorialProfileScreen(
    onCompose: () -> Unit,
    onFeed: () -> Unit,
    onExplore: () -> Unit,
    onNotifications: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val page = remember { runCatching { ProfileJson.load(context.assets) }.getOrNull() }
    var filterId by remember { mutableStateOf("all") }
    var view by remember { mutableStateOf(ArchiveView.Grid) }
    val cards = page?.entries.orEmpty().mapIndexed { index, entry -> entry.toShownCard(index) }.filter { card ->
        val matchesFilter = filterId == "all" || filterId in card.keywords
        val matchesView = view != ArchiveView.Saved || card.saved
        matchesFilter && matchesView
    }
    if (page == null) {
        Box(modifier.fillMaxSize().background(Paper), contentAlignment = Alignment.Center) {
            Text("프로필을 불러오지 못했어요.", color = Stone)
        }
        return
    }

    ProvideEditorialImages {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(Paper),
        ) {
            Masthead(onCompose = onCompose, onNotifications = onNotifications)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                ProfileHeading(page)
                ArchiveBar(
                    filters = page.filters,
                    filterId = filterId,
                    view = view,
                    onFilter = { filterId = it },
                    onView = { view = it },
                    onSearch = { filterId = "all" },
                )
                Mosaic(cards)
            }
            ProfileBar(onFeed = onFeed, onExplore = onExplore)
        }
    }
}

@Composable
private fun Masthead(onCompose: () -> Unit, onNotifications: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(Paper.copy(alpha = 0.8f))) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(64.dp)
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            HeaderButton(onClick = onCompose, description = "새 기록") {
                AssetIcon("profile_ic_add.svg", 12.833.dp, 12.833.dp, contentDescription = null)
            }
            Image(
                painter = painterResource(R.drawable.profile_logo),
                contentDescription = "로고",
                modifier = Modifier.size(64.dp),
                contentScale = ContentScale.Fit,
            )
            HeaderButton(onClick = onNotifications, description = "알림") {
                AssetIcon("profile_ic_bell.svg", 13.333.dp, 16.667.dp, contentDescription = null)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(HeaderLine))
    }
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
            .semantics { contentDescription = description }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        icon()
    }
}

@Composable
private fun ProfileHeading(page: ProfilePage) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Avatar(page.avatar)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            ) {
                Text(
                    text = "@${page.handle}",
                    color = Stone,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Mist)
                        .padding(vertical = 8.dp),
                ) {
                    page.stats.forEach { stat ->
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = stat.value,
                                color = Ink,
                                fontFamily = SerifFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 20.sp,
                                lineHeight = 28.sp,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = stat.label,
                                color = Stone,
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
        FlowRow(
            modifier = Modifier.padding(bottom = 8.dp, end = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            page.tastes.forEach { taste ->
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

@Composable
private fun Avatar(image: String) {
    val shape = RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp, bottomStart = 12.dp, bottomEnd = 12.dp)
    Box {
        Box(
            modifier = Modifier
                .size(width = 80.dp, height = 96.dp)
                .clip(shape)
                .background(Field),
        ) {
            Image(
                painter = painterResource(profileImage(image)),
                contentDescription = "프로필",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 4.dp, y = 4.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(ChipBlue),
            contentAlignment = Alignment.Center,
        ) {
            AssetIcon("profile_ic_badge.svg", 12.833.dp, 12.833.dp, contentDescription = null)
        }
    }
}

@Composable
private fun ArchiveBar(
    filters: List<ProfileFilter>,
    filterId: String,
    view: ArchiveView,
    onFilter: (String) -> Unit,
    onView: (ArchiveView) -> Unit,
    onSearch: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(White.copy(alpha = 0.8f))
            .padding(top = 8.dp),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 36.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ViewButton(selected = view == ArchiveView.Grid, onClick = { onView(ArchiveView.Grid) }) {
                    AssetIcon("profile_ic_grid.svg", 13.5.dp, 13.5.dp, contentDescription = "격자")
                }
                ViewButton(selected = view == ArchiveView.Archive, onClick = { onView(ArchiveView.Archive) }) {
                    AssetIcon("profile_ic_rows.svg", 16.125.dp, 12.dp, contentDescription = "보관")
                }
                ViewButton(selected = view == ArchiveView.Saved, onClick = { onView(ArchiveView.Saved) }) {
                    AssetIcon("profile_ic_saved.svg", 11.667.dp, 15.dp, contentDescription = "저장")
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Field)
                        .clickable(onClick = onSearch)
                        .padding(6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AssetIcon("profile_ic_search.svg", 15.dp, 15.dp, contentDescription = "검색")
                }
                filters.forEach { item ->
                    FilterChip(
                        item = item,
                        selected = item.id == filterId,
                        onClick = { onFilter(item.id) },
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(LineSoft))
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
                .background(if (selected) Powder.primary else Color.Transparent),
        )
    }
}

@Composable
private fun FilterChip(
    item: ProfileFilter,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val ink = if (selected) White else Stone
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) Powder.primary else Field)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = item.label,
            color = ink,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.6.sp,
        )
        item.count?.let { count ->
            Text(
                text = count,
                color = ink.copy(alpha = 0.7f),
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp,
                lineHeight = 14.sp,
                letterSpacing = 0.8.sp,
            )
        }
    }
}

@Composable
private fun Mosaic(cards: List<ShownCard>) {
    if (cards.isEmpty()) {
        Text(
            text = "이 키워드의 기록이 없어요.",
            color = Stone,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 28.dp),
        )
        return
    }
    val left = cards.filterIndexed { index, _ -> index % 2 == 0 }
    val right = cards.filterIndexed { index, _ -> index % 2 == 1 }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 64.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        CardColumn(left, Modifier.weight(1f))
        CardColumn(right, Modifier.weight(1f).padding(top = if (right.isNotEmpty()) 16.dp else 0.dp))
    }
}

@Composable
private fun CardColumn(cards: List<ShownCard>, modifier: Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        cards.forEach { ArchiveTile(it) }
    }
}

@Composable
private fun ArchiveTile(card: ShownCard) {
    val shape = RoundedCornerShape(
        topStart = card.topRadius,
        topEnd = card.topRadius,
        bottomStart = 12.dp,
        bottomEnd = 12.dp,
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(White),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(card.imageHeight)
                .background(Field),
        ) {
            Image(
                painter = painterResource(card.image),
                contentDescription = card.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Text(
                text = card.badge,
                color = card.badgeInk,
                fontWeight = FontWeight.Medium,
                fontSize = 10.sp,
                lineHeight = 14.sp,
                letterSpacing = 0.8.sp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .clip(CircleShape)
                    .background(card.badgeBackground)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        Column(Modifier.padding(12.dp)) {
            Text(
                text = card.title,
                color = Ink,
                fontWeight = FontWeight.Medium,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                letterSpacing = 0.16.sp,
            )
            Text(
                text = card.subtitle,
                color = Stone,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = card.date,
                    color = Stone,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    letterSpacing = 0.8.sp,
                )
                if (card.saved) {
                    AssetIcon("profile_ic_bookmark.svg", 9.333.dp, 12.dp, contentDescription = null)
                } else {
                    AssetIcon("profile_ic_heart.svg", 13.333.dp, 12.233.dp, contentDescription = null)
                }
            }
        }
    }
}

@Composable
private fun ProfileBar(onFeed: () -> Unit, onExplore: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Paper.copy(alpha = 0.85f))
            .navigationBarsPadding()
            .height(64.dp)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        BarItem("profile_ic_nav_feed.svg", 16.5.dp, 14.667.dp, "피드", onFeed)
        BarItem("profile_ic_nav_explore.svg", 18.333.dp, 18.333.dp, "탐색", onExplore)
        BarItem("profile_ic_nav_profile.svg", 14.dp, 14.dp, "프로필", onClick = {})
    }
}

@Composable
private fun BarItem(
    icon: String,
    width: Dp,
    height: Dp,
    label: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(56.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        AssetIcon(icon, width, height, contentDescription = null)
        Text(
            text = label,
            color = Ink,
            fontWeight = FontWeight.Medium,
            fontSize = 10.sp,
            lineHeight = 14.sp,
            letterSpacing = 0.5.sp,
        )
    }
}

private fun ProfileEntry.toShownCard(index: Int): ShownCard {
    val shape = mosaic[index % mosaic.size]
    val (badgeBackground, badgeInk) = badgeColors(tone)
    return ShownCard(
        title = title,
        subtitle = subtitle,
        date = date,
        badge = badge,
        badgeBackground = badgeBackground,
        badgeInk = badgeInk,
        image = profileImage(image),
        imageHeight = shape.first.dp,
        topRadius = shape.second.dp,
        saved = saved,
        keywords = keywords,
    )
}

private fun tasteColors(tone: String): Pair<Color, Color> = when (tone) {
    "blue" -> ChipBlue to ChipBlueInk
    "rose" -> ChipRose to ChipRoseInk
    "line" -> Line to Stone
    else -> Field to Stone
}

private fun badgeColors(tone: String): Pair<Color, Color> = when (tone) {
    "blue" -> ChipBlue.copy(alpha = 0.9f) to ChipBlueInk
    "rose" -> ChipRose.copy(alpha = 0.9f) to ChipRoseInk
    "stone" -> Line.copy(alpha = 0.9f) to Stone
    else -> White.copy(alpha = 0.72f) to Ink
}

private fun profileImage(key: String): Int = when (key) {
    "avatar" -> R.drawable.profile_avatar
    "tea" -> R.drawable.profile_card_tea
    "coffee" -> R.drawable.profile_card_coffee
    "vase" -> R.drawable.profile_card_vase
    "herbs" -> R.drawable.profile_card_herbs
    "linen" -> R.drawable.profile_card_linen
    "incense" -> R.drawable.profile_card_incense
    else -> R.drawable.profile_avatar
}
