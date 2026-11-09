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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.arch.sns.core.model.User
import java.io.File

@Composable
fun UserAvatar(
    user: User,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    val colors = MaterialTheme.colorScheme
    val palette = listOf(
        colors.secondaryContainer,
        colors.tertiaryContainer,
        colors.primaryContainer,
        colors.surfaceContainerHigh,
        colors.secondary,
    )
    val color = palette[user.id.hashCode().mod(palette.size).let { if (it < 0) it + palette.size else it }]
    val photo = user.photoPath
    if (!photo.isNullOrBlank()) {
        UserPhoto(
            path = photo,
            name = user.displayName,
            modifier = modifier.size(size),
        )
        return
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = user.displayName.take(1),
            color = colors.onSurface,
            style = if (size >= 64.dp) {
                MaterialTheme.typography.headlineSmall
            } else {
                MaterialTheme.typography.titleMedium
            },
        )
    }
}

@Composable
fun UserPhoto(
    path: String,
    name: String,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
) {
    AsyncImage(
        model = if (path.startsWith("content:") || path.startsWith("file:")) path else File(path),
        contentDescription = name,
        contentScale = ContentScale.Crop,
        modifier = modifier.clip(shape),
    )
}
