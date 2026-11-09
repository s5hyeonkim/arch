package com.arch.sns.feature.post

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 화면 크기 기호. [expand]면 "전체 화면"(네 모서리 꺾쇠가 바깥을 향함),
 * 아니면 "화면 줄이기"(꺾쇠가 가운데를 향함). 글자 없이 기호만 둔다.
 */
@Composable
internal fun ScreenSizeButton(
    expand: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    buttonSize: Dp = 36.dp,
) {
    val color = MaterialTheme.colorScheme.onSurface
    Box(
        modifier
            .size(buttonSize)
            .clip(CircleShape)
            .clickable(onClickLabel = if (expand) "전체 화면" else "화면 줄이기", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(buttonSize * 0.5f)) {
            // 여기의 size는 그리기 영역(DrawScope.size)
            val w = size.width
            val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val arm = w * 0.28f
            // 꺾쇠 꼭짓점: 전체 화면이면 바깥 모서리, 줄이기면 가운데 가까이
            val g = if (expand) w * 0.06f else w * 0.42f
            // 팔이 뻗는 방향: 전체 화면이면 안쪽(+), 줄이기면 바깥쪽(-)
            val s = if (expand) 1f else -1f
            val corners = listOf(
                Triple(g, g, Pair(s, s)),
                Triple(w - g, g, Pair(-s, s)),
                Triple(g, w - g, Pair(s, -s)),
                Triple(w - g, w - g, Pair(-s, -s)),
            )
            for ((x, y, d) in corners) {
                val path = Path().apply {
                    moveTo(x + d.first * arm, y)
                    lineTo(x, y)
                    lineTo(x, y + d.second * arm)
                }
                drawPath(path, color, style = stroke)
            }
        }
    }
}
