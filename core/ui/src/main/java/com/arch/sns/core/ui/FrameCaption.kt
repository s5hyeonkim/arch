package com.arch.sns.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.model.NoteBlock
import com.arch.sns.core.model.NoteFrame

/**
 * 장 바로 아래 캡션 한 줄(명세, 2026-11-05). 매거진 사진 캡션처럼 지금 장을 알려 준다.
 * - 블록: `02 · 글렌그란트 15년 — 시음`
 * - 사진: `01 · 비 오는 창가`(캡션 없으면 `01 · 사진`)
 * 장이 둘 이상이면 끝에 ▾. 누르면 아래로 장 목록([PostFrameRow])이 펼쳐지고, 다시 누르거나 목록에서 장을 고르면 접힌다.
 */
@Composable
fun FrameCaption(
    postId: String,
    blocks: List<NoteBlock>,
    frames: List<NoteFrame>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (frames.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val index = selected.coerceIn(0, frames.lastIndex)
    val many = frames.size > 1
    var open by rememberSaveable(postId) { mutableStateOf(false) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(enabled = many, onClickLabel = if (open) "장 목록 접기" else "장 목록 펼치기") { open = !open },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (many) {
                Text(
                    text = "%02d".format(index + 1),
                    color = colors.onSurface,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp,
                )
                Text("·", color = colors.outline, fontSize = 11.sp)
            }
            Text(
                text = captionOf(blocks, frames[index]),
                color = colors.onSurfaceVariant,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (many) {
                Text(if (open) "▴" else "▾", color = colors.outline, fontSize = 11.sp)
            }
        }
        if (many) {
            AnimatedVisibility(visible = open) {
                PostFrameRow(
                    blocks = blocks,
                    frames = frames,
                    selected = index,
                    onSelect = { onSelect(it); open = false },
                    modifier = Modifier.padding(bottom = 2.dp),
                )
            }
        }
    }
}

/** 장의 캡션 글. 블록은 타이틀 — 키워드, 사진은 글쓴이 캡션. */
fun captionOf(blocks: List<NoteBlock>, frame: NoteFrame): String {
    if (!frame.photoKey.isNullOrBlank()) return frame.caption?.ifBlank { null } ?: "사진"
    val block = frame.blockId?.let { id -> blocks.find { it.id == id } } ?: blocks.find { it.id == frame.id }
    return when {
        block == null -> "기록"
        block.unavailable -> "볼 수 없는 기록"
        block.title.isBlank() -> block.keyword
        else -> "${block.title} — ${block.keyword}"
    }
}
