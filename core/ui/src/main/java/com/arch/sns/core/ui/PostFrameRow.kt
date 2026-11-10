package com.arch.sns.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.designsystem.Powder
import com.arch.sns.core.designsystem.keywordTint
import com.arch.sns.core.model.NoteFrame
import com.arch.sns.core.model.Post

/**
 * 발행된 글의 장 줄(피드·글 상세 공용). 사진은 작은 썸네일, 블록은 타이틀만 적은 옅은 알.
 * 보기만 한다(끌기·빼기 없음). 누르면 그 장으로 넘어간다. 장이 하나면 그리지 않는다.
 */
@Composable
fun PostFrameRow(
    post: Post,
    frames: List<NoteFrame>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (frames.size < 2) return
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        frames.forEachIndexed { index, frame ->
            val shape = RoundedCornerShape(14.dp)
            val photo = frame.photoKey
            val block = if (photo.isNullOrBlank()) {
                frame.blockId?.let { id -> post.blocks.find { it.id == id } } ?: post.blocks.find { it.id == frame.id }
            } else {
                null
            }
            // 조용한 장 줄(2026-11-05): 바탕색·굵은 글씨·키워드 색 없이 옅은 테두리와 작은 글씨.
            // 고른 장만 옅은 회색으로 채우고 글자를 진하게 한다.
            val chosen = index == selected
            Row(
                Modifier
                    .height(28.dp)
                    .widthIn(max = 150.dp)
                    .clip(shape)
                    .background(if (chosen) colors.surfaceContainerHigh else Color.Transparent)
                    .border(1.dp, colors.onSurface.copy(alpha = if (chosen) 0f else 0.10f), shape)
                    .clickable { onSelect(index) }
                    .padding(start = if (photo.isNullOrBlank()) 10.dp else 3.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!photo.isNullOrBlank()) {
                    Box(Modifier.size(22.dp).clip(RoundedCornerShape(11.dp))) {
                        RemoteImage(photo, Modifier.fillMaxSize(), thumb = true)
                    }
                } else {
                    Text(
                        text = when {
                            block == null -> "기록"
                            block.unavailable -> "볼 수 없는 기록"
                            block.title.isBlank() -> block.keyword
                            else -> block.title
                        },
                        color = if (chosen) colors.onSurface else colors.onSurfaceVariant,
                        fontSize = 11.sp,
                        fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
