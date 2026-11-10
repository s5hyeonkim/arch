package com.arch.sns.feature.post

import com.arch.sns.core.designsystem.Powder
import com.arch.sns.core.designsystem.keywordTint
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.ui.frameOutline
import com.arch.sns.core.domain.composer.DraftFrame
import com.arch.sns.core.domain.rules.RawField
import kotlin.math.roundToInt

/**
 * 글쓰기 맨 위의 장 자리. 장들을 옆으로 넘겨 보고, **마지막 칸은 늘 더하기**(사진 / 블록 버튼 두 개)다.
 * 장이 없으면 더하기 칸 하나만 있다. [selected]가 장 수와 같으면 더하기 칸을 보고 있는 것.
 * 장을 누르면 그 장부터 크게 보기.
 */
@Composable
internal fun WritingStage(
    frames: List<DraftFrame>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onOpen: (Int) -> Unit,
    onAddPhoto: () -> Unit,
    onAddBlock: () -> Unit,
    photoEnabled: Boolean,
    blockEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val pages = frames.size + 1
    val pager = rememberPagerState(initialPage = selected.coerceIn(0, frames.size)) { pages }
    // 장 줄에서 고르면 그 장으로 넘긴다.
    LaunchedEffect(selected, pages) {
        val target = selected.coerceIn(0, frames.size)
        if (pager.currentPage != target) pager.animateScrollToPage(target)
    }
    // 손으로 넘기면 장 줄의 고른 장도 따라간다.
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { page -> onSelect(page) }
    }
    HorizontalPager(
        state = pager,
        pageSpacing = 10.dp,
        modifier = modifier
            .fillMaxWidth()
            .height(160.dp),
    ) { page ->
        val frame = frames.getOrNull(page)
        if (frame == null) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EmptyAddButton("사진", "+", photoEnabled, onAddPhoto, Modifier.weight(1f))
                EmptyAddButton("기록", "@", blockEnabled, onAddBlock, Modifier.weight(1f))
            }
            return@HorizontalPager
        }
        Box(
            Modifier
                .fillMaxSize()
                .clip(shape)
                .frameOutline(shape)
                .clickable { onOpen(page) },
        ) {
            when (frame) {
                is DraftFrame.Photo -> LocalPhoto(frame.storagePath, Modifier.fillMaxSize())
                is DraftFrame.PublishedBlock -> StageBlock(frame.keyword, frame.title, frame.fields)
                is DraftFrame.LinkedBlock -> StageBlock(frame.keyword, frame.title, frame.fields)
            }
            val position = if (page == 0) "표지 · 1 / ${frames.size}" else "${page + 1} / ${frames.size}"
            Text(
                text = position,
                color = colors.surface,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .background(colors.onSurface.copy(alpha = 0.72f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
            Text(
                text = "눌러서 크게 보기",
                color = colors.onSurface,
                fontSize = 11.sp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp)
                    .background(colors.background.copy(alpha = 0.88f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun StageBlock(keyword: String, title: String, fields: List<RawField>) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxSize()
            .background(colors.surfaceContainerLowest)
            .padding(start = 16.dp, end = 16.dp, top = 40.dp, bottom = 40.dp),
        // 블록은 장 세로 가운데. 위아래 40dp는 위치 표시·크게 보기 안내 자리
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Text(
            text = title.ifBlank { "@$keyword" },
            fontFamily = SerifFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        fields.filter { it.key.isNotBlank() }.take(3).forEach { field ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(field.key, color = colors.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.padding(end = 4.dp))
                Text(
                    // 백분율은 %를 안 붙여 적어도 붙여 보인다
                    text = field.raw.trim().let { raw ->
                        when {
                            raw.isEmpty() -> "—"
                            field.typeLabel?.trim() == "백분율" && !raw.endsWith("%") -> "$raw%"
                            else -> raw
                        }
                    },
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * 장 아래, 제목 위의 장 줄. 사진은 썸네일, 블록은 `@키워드 타이틀` pill.
 * 고른 pill에 테두리와 ×. 표지(맨 앞 장)는 장 줄에 따로 표시하지 않는다. 길게 눌러 좌우로 끌면 순서가 바뀐다.
 * 끝의 +는 더하지 않고 장 자리를 마지막 더하기 칸으로 넘긴다(더하기 버튼은 장 자리에만).
 * 오른쪽 끝에 공개 토글. 장이 없으면 줄은 비워 두고 공개 토글만 남는다.
 */
@Composable
internal fun WritingFrameRow(
    frames: List<DraftFrame>,
    selected: Int,
    enabled: Boolean,
    isPublic: Boolean,
    onSelect: (Int) -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
    onRemove: (Int) -> Unit,
    onToggleVisibility: () -> Unit,
    /** 끝의 +. 장 자리를 더하기 칸으로 넘긴다. */
    onGoToAdd: () -> Unit = {},
    /** 3초 안내 중인 장 id. 이 장만 흐리게. 안내가 끝나면 null이라 바로 진해진다. */
    noticingId: String? = null,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val gapDp = 6.dp
    val gapPx = with(density) { gapDp.toPx() }
    val widths = remember { mutableStateMapOf<Int, Float>() }
    var dragging by remember { mutableIntStateOf(-1) }
    var dragX by remember { mutableFloatStateOf(0f) }

    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(gapDp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 끄는 동안 놓일 자리. 그 사이의 pill들은 끄는 pill 한 칸만큼 미리 비켜 준다(2026-11-06).
            val target = if (dragging >= 0) dropIndex(dragging, dragX, frames.lastIndex, widths, gapPx) else -1
            val dragStep = if (dragging >= 0) (widths[dragging] ?: 0f) + gapPx else 0f
            frames.forEachIndexed { index, frame ->
                val isDragging = index == dragging
                val shiftTarget = when {
                    dragging < 0 || isDragging -> 0f
                    index in (dragging + 1)..target -> -dragStep
                    index in target until dragging -> dragStep
                    else -> 0f
                }
                val animatedShift by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = shiftTarget,
                    animationSpec = androidx.compose.animation.core.spring(
                        dampingRatio = 0.75f,
                        stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
                    ),
                    label = "pillShift",
                )
                // 놓는 순간에는 순서가 바뀌므로 비켜 둔 거리를 바로 0으로(튀지 않게).
                val shift = if (dragging < 0) 0f else animatedShift
                val lift by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (isDragging) 1.06f else 1f,
                    label = "pillLift",
                )
                FramePill(
                    frame = frame,
                    cover = index == 0,
                    selected = index == selected,
                    noticing = frame.id == noticingId,
                    onRemove = { onRemove(index) },
                    modifier = Modifier
                        .onSizeChanged { widths[index] = it.width.toFloat() }
                        .zIndex(if (isDragging) 1f else 0f)
                        .offset { IntOffset(if (isDragging) dragX.roundToInt() else shift.roundToInt(), if (isDragging) -6 else 0) }
                        .graphicsLayer {
                            scaleX = lift
                            scaleY = lift
                        }
                        .then(
                            if (!enabled) {
                                Modifier
                            } else {
                                // 고른 pill은 바로 끌어 옮긴다. 나머지는 길게 눌러 끈다
                                // (짧게 밀면 장 줄이 가로로 스크롤되어야 하므로).
                                Modifier.pointerInput(frames.size, index, index == selected) {
                                    val start: (androidx.compose.ui.geometry.Offset) -> Unit = {
                                        dragging = index
                                        dragX = 0f
                                    }
                                    val end: () -> Unit = {
                                        val from = dragging
                                        val to = dropIndex(from, dragX, frames.lastIndex, widths, gapPx)
                                        dragging = -1
                                        dragX = 0f
                                        if (from >= 0 && from != to) onMove(from, to)
                                    }
                                    val cancel: () -> Unit = {
                                        dragging = -1
                                        dragX = 0f
                                    }
                                    if (index == selected) {
                                        detectHorizontalDragGestures(
                                            onDragStart = start,
                                            onDragEnd = end,
                                            onDragCancel = cancel,
                                            onHorizontalDrag = { change, amount ->
                                                change.consume()
                                                dragX += amount
                                            },
                                        )
                                    } else {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = start,
                                            onDragEnd = end,
                                            onDragCancel = cancel,
                                            onDrag = { change, amount ->
                                                change.consume()
                                                dragX += amount.x
                                            },
                                        )
                                    }
                                }
                            },
                        )
                        .clickable(enabled = enabled) { onSelect(index) },
                )
            }
            if (frames.isNotEmpty()) {
                // 더하기 칸을 보고 있으면 테두리를 진하게.
                val onAddPage = selected >= frames.size
                Box(
                    Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .border(if (onAddPage) 1.25.dp else 1.dp, if (onAddPage) colors.onSurface else colors.outline, CircleShape)
                        .clickable(enabled = enabled, onClickLabel = "더하기 칸으로", onClick = onGoToAdd),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("+", color = colors.onSurfaceVariant, fontSize = 18.sp)
                }
            }
        }
        Text(
            text = if (isPublic) "공개 ▾" else "비공개 ▾",
            fontSize = 12.sp,
            color = colors.onSurfaceVariant,
            modifier = Modifier
                .padding(start = 8.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(colors.surfaceContainerLowest)
                .border(1.dp, colors.outlineVariant, RoundedCornerShape(16.dp))
                .clickable(enabled = enabled, onClick = onToggleVisibility)
                .padding(horizontal = 10.dp, vertical = 7.dp),
        )
    }
}

/** 끈 거리만큼 이웃 pill의 절반을 넘을 때마다 한 칸씩 옮긴다. pill 폭이 서로 달라도 맞는다. */
private fun dropIndex(from: Int, dx: Float, last: Int, widths: Map<Int, Float>, gap: Float): Int {
    if (from < 0) return from
    var to = from
    var rest = dx
    if (dx > 0) {
        while (to < last) {
            val step = (widths[to + 1] ?: 0f) + gap
            if (rest < step / 2) break
            rest -= step
            to++
        }
    } else {
        while (to > 0) {
            val step = (widths[to - 1] ?: 0f) + gap
            if (-rest < step / 2) break
            rest += step
            to--
        }
    }
    return to
}

@Composable
private fun FramePill(
    frame: DraftFrame,
    cover: Boolean,
    selected: Boolean,
    noticing: Boolean,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val background = when (frame) {
        is DraftFrame.Photo -> colors.surfaceContainerHigh
        // 블록은 키워드마다 고정된 파스텔
        is DraftFrame.PublishedBlock -> keywordTint(frame.keyword)
        is DraftFrame.LinkedBlock -> keywordTint(frame.keyword)
    }
    // 한 알 안에 [내용][×]. ×는 고른 pill에만, 글자(또는 사진) 바로 옆에.
    Row(
        modifier
            .height(36.dp)
            // 발행 안내 3초 동안은 알 전체(바탕 포함)를 흐리게. 되돌리면 빠지고, 끝나면 진해진다.
            .alpha(if (noticing || (frame is DraftFrame.Photo && frame.uploading)) 0.45f else 1f)
            .clip(shape)
            .background(background)
            // 고른 장의 테두리(2026-11-06): 2dp는 무거워 1.25dp로.
            .then(if (selected) Modifier.border(1.25.dp, colors.onSurface, shape) else Modifier)
            .then(if (frame is DraftFrame.Photo && frame.uploadFailed) Modifier.border(2.dp, colors.error, shape) else Modifier)
            .padding(start = if (frame is DraftFrame.Photo) 3.dp else 12.dp, end = if (selected) 4.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        when (frame) {
            is DraftFrame.Photo -> Box(
                Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(13.dp)),
            ) {
                LocalPhoto(frame.storagePath, Modifier.fillMaxSize())
            }
            is DraftFrame.PublishedBlock, is DraftFrame.LinkedBlock -> {
                val (keyword, title) = when (frame) {
                    is DraftFrame.PublishedBlock -> frame.keyword to frame.title
                    is DraftFrame.LinkedBlock -> frame.keyword to frame.title
                    else -> "" to ""
                }
                Text(
                    text = if (title.isBlank()) "@$keyword" else "@$keyword $title",
                    color = Powder.ink,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (selected) {
            Box(
                Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .clickable(onClickLabel = "장에서 빼기", onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                Text("×", color = colors.onSurfaceVariant, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun EmptyAddButton(label: String, mark: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .fillMaxSize()
            .clip(shape)
            .border(1.dp, colors.outlineVariant, shape)
            .clickable(enabled = enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(mark, color = colors.onSurfaceVariant, fontSize = 32.sp, fontWeight = FontWeight.Light)
        Text(label, color = colors.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}
