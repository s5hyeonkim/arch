package com.arch.sns.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.arch.sns.core.designsystem.LocalArchSpacing
import kotlin.math.roundToInt

/** 장 줄 한 칸의 표시용. */
data class FrameChip(
    val id: String,
    /** 사진이면 "사진", 블록이면 "@키워드 타이틀" */
    val label: String,
    val isPhoto: Boolean = false,
)

/**
 * 작은 장 줄. 작성 화면에서는 누르면 장 상세.
 * [onMove]가 있으면 길게 눌러 좌우로 끌어 순서를 바꾼다.
 */
@Composable
fun FrameStrip(
    frames: List<FrameChip>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onMove: ((from: Int, to: Int) -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val space = LocalArchSpacing.current
    val density = LocalDensity.current
    var dragging by remember { mutableIntStateOf(-1) }
    var dragX by remember { mutableFloatStateOf(0f) }
    var chipWidth by remember { mutableFloatStateOf(with(density) { 72.dp.toPx() }) }

    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        frames.forEachIndexed { index, frame ->
            val active = index == selected
            val isDragging = index == dragging
            Text(
                text = frame.label,
                color = if (active) colors.onSurface else colors.onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .onSizeChanged { if (it.width > 0) chipWidth = it.width.toFloat() }
                    .zIndex(if (isDragging) 1f else 0f)
                    .offset {
                        IntOffset(if (isDragging) dragX.roundToInt() else 0, 0)
                    }
                    .background(
                        if (active) colors.secondaryContainer else colors.surfaceContainer,
                        MaterialTheme.shapes.extraSmall,
                    )
                    .then(
                        if (active) {
                            Modifier.border(1.dp, colors.outlineVariant, MaterialTheme.shapes.extraSmall)
                        } else {
                            Modifier
                        },
                    )
                    .then(
                        if (onMove != null) {
                            Modifier.pointerInput(frames, index) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        dragging = index
                                        dragX = 0f
                                    },
                                    onDragEnd = {
                                        val from = dragging
                                        val steps = if (chipWidth > 0f) {
                                            (dragX / (chipWidth + with(density) { space.xs.toPx() })).roundToInt()
                                        } else {
                                            0
                                        }
                                        val to = (from + steps).coerceIn(0, frames.lastIndex)
                                        dragging = -1
                                        dragX = 0f
                                        if (from >= 0 && from != to) onMove(from, to)
                                    },
                                    onDragCancel = {
                                        dragging = -1
                                        dragX = 0f
                                    },
                                    onDrag = { change, amount: Offset ->
                                        change.consume()
                                        dragX += amount.x
                                    },
                                )
                            }
                        } else {
                            Modifier.clickable { onSelect(index) }
                        },
                    )
                    .then(
                        if (onMove != null) Modifier.clickable { onSelect(index) } else Modifier,
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
    }
}
