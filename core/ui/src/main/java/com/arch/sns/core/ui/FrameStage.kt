package com.arch.sns.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.designsystem.LocalArchSpacing
import com.arch.sns.core.domain.model.Field

/**
 * 장 상세의 크게 보는 장. 사진 슬롯 또는 블록 모든 칸.
 */
@Composable
fun FrameStage(
    label: String,
    isPhoto: Boolean,
    fields: List<Field> = emptyList(),
    keyword: String? = null,
    title: String? = null,
    archive: String? = null,
    placeholder: String? = null,
    photo: (@Composable () -> Unit)? = null,
    onPrev: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
    onReopen: (() -> Unit)? = null,
    /** true면 ✎ 대신 글자 버튼 "복사해 고치기"(남의 블록, 2026-11-05). */
    reopenAsCopy: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val space = LocalArchSpacing.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(space.md),
        verticalArrangement = Arrangement.spacedBy(space.md),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = colors.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
            )
            // 글자 대신 기호: ✎ 이 블록 고치기(이 글에서 쓴 내 블록만), × 장에서 빼기
            Row(horizontalArrangement = Arrangement.spacedBy(space.xs)) {
                if (onReopen != null) {
                    if (reopenAsCopy) {
                        Text(
                            text = "복사해 고치기",
                            color = colors.onSurface,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .height(40.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .border(1.dp, colors.outlineVariant, androidx.compose.foundation.shape.CircleShape)
                                .clickable(onClickLabel = "내 블록으로 복사해 고치기", onClick = onReopen)
                                .padding(horizontal = 14.dp)
                                .wrapContentHeight(),
                        )
                    } else {
                        StageSymbol("✎", "이 블록 고치기", onReopen)
                    }
                }
                if (onRemove != null) {
                    StageSymbol("×", "장에서 빼기", onRemove)
                }
            }
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(colors.surfaceContainerLowest, MaterialTheme.shapes.medium)
                .frameOutline(MaterialTheme.shapes.medium),
            contentAlignment = Alignment.Center,
        ) {
            when {
                isPhoto && photo != null -> photo()
                isPhoto -> Text("사진", color = colors.onSurfaceVariant)
                placeholder != null -> Text(placeholder, color = colors.onSurfaceVariant)
                // 짧으면 장 세로 가운데, 길면 장을 채우고 안에서 스크롤.
                else -> Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(space.sm),
                ) {
                    BlockCard(
                        keyword = keyword.orEmpty(),
                        title = title.orEmpty(),
                        fields = fields,
                        archive = archive,
                        compact = false,
                        outlined = false,
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(onClick = { onPrev?.invoke() }, enabled = onPrev != null) {
                Text("이전")
            }
            TextButton(onClick = { onNext?.invoke() }, enabled = onNext != null) {
                Text("다음")
            }
        }
    }
}

@Composable
private fun StageSymbol(symbol: String, description: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    androidx.compose.foundation.layout.Box(
        Modifier
            .size(40.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .border(1.dp, colors.outlineVariant, androidx.compose.foundation.shape.CircleShape)
            .clickable(onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, color = colors.onSurface, fontSize = 17.sp)
    }
}
