package com.arch.sns.feature.post

import com.arch.sns.core.data.toDomainBlock
import com.arch.sns.core.ui.PAGE_NUMBER_ROOM
import androidx.compose.foundation.layout.Column
import com.arch.sns.core.ui.PageNumber
import com.arch.sns.core.designsystem.Powder
import com.arch.sns.core.designsystem.keywordTint
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.model.NoteBlock
import com.arch.sns.core.model.NoteFrame
import com.arch.sns.core.model.archiveLabelOf
import com.arch.sns.core.ui.BlockCard
import com.arch.sns.core.ui.frameOutline
import com.arch.sns.core.ui.FrameCarousel
import com.arch.sns.core.ui.RemoteImage

/**
 * 글 상세의 장. 글쓰기와 같은 배치: 위에 장(옆으로 넘김), 아래 장 줄.
 * 장 위에 "@키워드 타이틀" 줄은 두지 않는다(블록 카드 안에 이미 있음, 2026-11-04).
 */
@Composable
internal fun PostStage(
    blocks: List<NoteBlock>,
    frames: List<NoteFrame>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (frames.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val pager = rememberPagerState(initialPage = selected.coerceIn(0, frames.lastIndex)) { frames.size }
    LaunchedEffect(selected, frames.size) {
        val target = selected.coerceIn(0, frames.lastIndex)
        if (pager.currentPage != target) pager.animateScrollToPage(target)
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { onSelect(it) }
    }
    val hasPhoto = frames.any { !it.photoKey.isNullOrBlank() }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // 글마다 한 높이: 사진이 있으면 4:5, 블록만 있으면 가장 긴 블록에 맞춘다.
        Box(Modifier.fillMaxWidth()) {
            FrameCarousel(pageCount = frames.size, hasPhoto = hasPhoto, state = pager) { page, fill ->
                val frame = frames.getOrNull(page) ?: return@FrameCarousel
                val shape = RoundedCornerShape(16.dp)
                val photo = frame.photoKey
                // 블록 장은 키워드 틴트를 옅게 푼 바탕(피드와 같은 색), 사진 장은 흰 바탕.
                val frameBlock = if (photo.isNullOrBlank()) blocks.blockFor(frame)?.takeIf { !it.unavailable } else null
                Box(
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .clip(shape)
                        .background(frameBlock?.let { com.arch.sns.core.ui.blockFrameColor(it.keyword) } ?: colors.surfaceContainerLowest)
                        .frameOutline(shape),
                    // 블록은 장 세로 가운데
                    contentAlignment = Alignment.Center,
                ) {
                    if (!photo.isNullOrBlank()) {
                        RemoteImage(photo, Modifier.fillMaxSize())
                    } else {
                        val block = blocks.blockFor(frame)
                        when {
                            block == null -> Unit
                            block.unavailable -> Text(
                                "볼 수 없는 기록",
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.padding(24.dp),
                            )
                            // 짧으면 가운데, 길면 장을 채우고 안에서 스크롤(높이를 채우지 않아야 가운데에 선다)
                            else -> Box(
                                Modifier
                                    .fillMaxWidth()
                                    .then(if (fill) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                                    .padding(8.dp)
                                    // 장 안 맨 밑 페이지 번호와 겹치지 않게 아래를 비운다
                                    .padding(bottom = if (frames.size > 1) PAGE_NUMBER_ROOM else 0.dp),
                            ) {
                                BlockCard(
                                    keyword = block.keyword,
                                    title = block.title,
                                    fields = block.toDomainBlock().fields,
                                    archive = blocks.archiveLabelOf(block),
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
            // 페이지 번호: 장 안 맨 밑 가운데
            PageNumber(
                current = pager.currentPage,
                total = frames.size,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

