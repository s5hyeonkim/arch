package com.arch.sns.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 장 안 블록이 페이지 번호 위로 비워 둘 높이(번호 높이 + 위아래 여백). */
val PAGE_NUMBER_ROOM: Dp = 36.dp

/**
 * 장 안 맨 밑 가운데의 페이지 번호 `- 1 / 4 -`(2026-11-04). 장이 하나면 그리지 않는다.
 * 사진 위에서도 읽히도록 옅은 바탕의 작은 알에 넣는다. 놓는 자리는 부르는 쪽이 정한다
 * (`Modifier.align(Alignment.BottomCenter)`).
 */
@Composable
fun PageNumber(current: Int, total: Int, modifier: Modifier = Modifier) {
    if (total < 2) return
    Text(
        text = "- ${current + 1} / $total -",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 10.sp,
        letterSpacing = 1.sp,
        modifier = modifier
            .padding(bottom = 8.dp)
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.78f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}
