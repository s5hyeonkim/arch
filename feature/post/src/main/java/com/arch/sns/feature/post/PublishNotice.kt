package com.arch.sns.feature.post

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.composer.Composer
import kotlin.math.ceil

/**
 * 블록 발행 안내. 장 줄에는 이미 흐리게 들어가 있고, 3초를 세어 확정한다.
 * "3초 뒤 확정 → 2 → 1"과 줄어드는 막대를 보이고, 그동안 되돌리기를 받는다.
 * 실제 확정은 ViewModel의 같은 3초 타이머가 한다(이 화면은 보여 주기만).
 * [key]가 바뀌면(새 안내) 다시 센다.
 */
@Composable
fun PublishNotice(
    keyword: String,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
    key: Any? = keyword,
    durationMs: Long = Composer.PUBLISH_UNDO_MS,
) {
    val colors = MaterialTheme.colorScheme
    val left = remember(key) { Animatable(1f) }
    LaunchedEffect(key) {
        left.snapTo(1f)
        left.animateTo(0f, tween(durationMillis = durationMs.toInt(), easing = LinearEasing))
    }
    val seconds = ceil(left.value * durationMs / 1000f).toInt().coerceAtLeast(1)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(colors.inverseSurface),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = if (keyword.isBlank()) "기록을 장 줄에 넣었습니다" else "@$keyword 기록을 장 줄에 넣었습니다",
                    color = colors.inverseOnSurface,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "${seconds}초 뒤 확정",
                    color = colors.inverseOnSurface.copy(alpha = 0.7f),
                    fontSize = 11.sp,
                )
            }
            TextButton(onClick = onUndo) {
                Text(text = "되돌리기", color = colors.inversePrimary)
            }
        }
        // 남은 시간 막대
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 8.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(colors.inverseOnSurface.copy(alpha = 0.2f)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(left.value)
                    .height(3.dp)
                    .background(colors.inversePrimary),
            )
        }
    }
}
