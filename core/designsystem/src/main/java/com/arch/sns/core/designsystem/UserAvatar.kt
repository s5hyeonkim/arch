package com.arch.sns.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.arch.sns.core.model.User

private val AvatarColors = listOf(
    Powder.secondaryContainer,
    Powder.tertiaryFixed,
    Powder.secondaryFixed,
    Powder.primaryFixed,
    Powder.surfaceContainerHigh,
)

@Composable
fun UserAvatar(
    user: User,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    val color = AvatarColors[user.id.hashCode().mod(AvatarColors.size).let { if (it < 0) it + AvatarColors.size else it }]
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = user.displayName.take(1),
            color = Powder.onSurface,
            style = if (size >= 64.dp) {
                MaterialTheme.typography.headlineSmall
            } else {
                MaterialTheme.typography.titleMedium
            },
        )
    }
}
