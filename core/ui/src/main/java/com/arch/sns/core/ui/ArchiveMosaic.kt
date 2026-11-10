package com.arch.sns.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.designsystem.ReactionIcon
import com.arch.sns.core.designsystem.ReactionKind

/** 모자이크 타일 하나(마이 프로필 목록 · 탐색 결과 공용, 2026-11-06). */
data class ArchiveTileCard(
    val id: String,
    val title: String,
    val subtitle: String,
    /** 맨 아래 줄 왼쪽 글자. 프로필은 날짜, 탐색은 `BY 아이디`. */
    val date: String,
    val badge: String,
    val badgeBackground: Color,
    val badgeInk: Color,
    val photoKey: String?,
    val blockKeyword: String?,
    val blockTitle: String?,
    val archiveNo: Int?,
    val imageHeight: Dp,
    val topRadius: Dp,
    val liked: Boolean,
    val saved: Boolean,
    val keywords: List<String>,
    val isBlock: Boolean,
    val likeCount: Int,
    val saveCount: Int,
    /** 누를 때 열 장(탐색에서 맞은 블록의 장). */
    val frameIndex: Int = 0,
)

/** 모자이크의 높이·위 모서리 차례. index번째 타일의 (사진 높이, 위 모서리). */
private val mosaicShapes = listOf(224 to 28, 210 to 12, 168 to 12, 224 to 28, 210 to 12, 224 to 28)

/** 사진이 있으면 모자이크 높이, 없으면(글자 타일) 136dp. */
fun archiveTileImageHeight(index: Int, hasPhoto: Boolean): Dp =
    if (hasPhoto) mosaicShapes[index % mosaicShapes.size].first.dp else 136.dp

fun archiveTileTopRadius(index: Int): Dp = mosaicShapes[index % mosaicShapes.size].second.dp

/**
 * 프로필 목록의 두 줄 모자이크(2026-11-06 공용). 마이 프로필 목록과 탐색의 `@키워드` 결과가 같이 쓴다.
 * 왼쪽·오른쪽 기둥에 번갈아 놓고, 오른쪽 기둥은 16dp 내려 시작한다.
 */
@Composable
fun ArchiveMosaic(
    cards: List<ArchiveTileCard>,
    emptyLabel: String,
    onOpen: (ArchiveTileCard) -> Unit,
    modifier: Modifier = Modifier,
    bottomPadding: androidx.compose.ui.unit.Dp = 64.dp,
) {
    if (cards.isEmpty()) {
        Text(
            text = emptyLabel,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 28.dp),
        )
        return
    }
    val left = cards.filterIndexed { index, _ -> index % 2 == 0 }
    val right = cards.filterIndexed { index, _ -> index % 2 == 1 }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = bottomPadding),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        CardColumn(left, Modifier.weight(1f), onOpen)
        CardColumn(right, Modifier.weight(1f).padding(top = if (right.isNotEmpty()) 16.dp else 0.dp), onOpen)
    }
}

@Composable
private fun CardColumn(cards: List<ArchiveTileCard>, modifier: Modifier, onOpen: (ArchiveTileCard) -> Unit) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        cards.forEach { ArchiveTile(it, onClick = { onOpen(it) }) }
    }
}

@Composable
fun ArchiveTile(card: ArchiveTileCard, onClick: () -> Unit) {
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
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .clickable(onClick = onClick),
    ) {
        val photo = card.photoKey
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(card.imageHeight)
                .background(
                    if (photo.isNullOrBlank()) blockFrameColor(card.badge)
                    else MaterialTheme.colorScheme.surfaceContainer,
                )
                .then(if (photo.isNullOrBlank()) Modifier.blockFrameRules() else Modifier),
        ) {
            if (!photo.isNullOrBlank()) {
                // 글에 올린 첫 사진(예시 사진을 임의로 붙이지 않는다, 2026-11-05)
                RemoteImage(photo, Modifier.fillMaxSize(), contentDescription = card.title, thumb = true)
            } else {
                // 사진이 없는 글·블록: 블록 장처럼 흰 종이 + 위아래 얇은 선(2026-11-06).
                // 오른쪽 위 `키워드  ARCHIVE - No.012`, 다음 줄에 블록 타이틀(명조). 블록이 없으면 글 제목만.
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val keyword = card.blockKeyword
                    if (!keyword.isNullOrBlank()) {
                        Text(
                            // 블록 이름(키워드)과 발행 번호만(2026-11-06): `시음 - No.012`
                            text = listOfNotNull(keyword, card.archiveNo?.let { "No.%03d".format(it) }).joinToString(" - "),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                            lineHeight = 15.sp,
                            letterSpacing = 1.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = androidx.compose.ui.text.style.TextAlign.End,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Text(
                        text = card.blockTitle?.ifBlank { null } ?: card.title.ifBlank { card.subtitle },
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = com.arch.sns.core.designsystem.SerifFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp,
                        lineHeight = 24.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!photo.isNullOrBlank()) Text(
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
            // 제목 한 줄만. 제목이 없으면 그 자리에 본문(2026-11-06). 제목 아래 본문 줄은 없다.
            val heading = card.title.ifBlank { card.subtitle }
            if (heading.isNotBlank()) {
                Text(
                    text = heading,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium,
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    letterSpacing = 0.16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // 제목(과 본문)이 비면 그 자리를 두지 않는다(2026-11-09).
                    .padding(top = if (heading.isNotBlank()) 16.dp else 0.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    // 프로필은 날짜, 탐색은 `BY 아이디`
                    text = card.date,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    letterSpacing = 0.8.sp,
                )
                if (!card.isBlock) {
                    // 좋아요 수·담은 수(2026-11-06). 기호는 늘 색을 채운다(하트 빨강, 담기 초록).
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                            ReactionIcon(
                                ReactionKind.Like,
                                active = true,
                                contentDescription = "좋아요",
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = card.likeCount.toString(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                            ReactionIcon(
                                ReactionKind.Save,
                                active = true,
                                contentDescription = "담은 수",
                                modifier = Modifier.size(11.dp, 14.dp),
                            )
                            Text(
                                text = card.saveCount.toString(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }
}

