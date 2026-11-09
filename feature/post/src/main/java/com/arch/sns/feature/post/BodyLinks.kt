package com.arch.sns.feature.post

import com.arch.sns.core.designsystem.keywordTint
import com.arch.sns.core.designsystem.Powder
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.model.NoteBlock

/**
 * 본문 아래 링크. 이 글에서 발행한 블록. 누르면 해당 장으로 이동.
 */
@Composable
internal fun BodyLinks(
    blocks: List<NoteBlock>,
    onOpen: (NoteBlock) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (blocks.isEmpty()) return
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        blocks.forEach { block ->
            Text(
                text = if (block.unavailable) "볼 수 없는 블록" else "@${block.keyword} ${block.title}".trim(),
                color = Powder.ink,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    // 키워드마다 고정된 파스텔
                    .background(if (block.unavailable) Powder.nimbusCloud else keywordTint(block.keyword))
                    .clickable { onOpen(block) }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}
