package com.arch.sns.core.designsystem

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * 좋아요(빨강)·담기(초록) 색. [ArchTheme]이 제공한다. 화면은 이 토큰만 읽는다.
 * 누르지 않은 아이콘은 테마의 outline(회색 테두리)을 쓴다.
 */
data class ReactionColors(
    val liked: Color = Powder.liked,
    val saved: Color = Powder.saved,
)

val LocalReactionColors = staticCompositionLocalOf { ReactionColors() }

enum class ReactionKind { Like, Save }

@Composable
fun ReactionIcon(
    kind: ReactionKind,
    active: Boolean,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    val ink = LocalReactionColors.current
    val tint = when {
        active && kind == ReactionKind.Like -> ink.liked
        active && kind == ReactionKind.Save -> ink.saved
        else -> MaterialTheme.colorScheme.outline
    }
    Icon(
        imageVector = reactionImage(kind, active),
        contentDescription = contentDescription,
        modifier = modifier,
        tint = tint,
    )
}

private fun reactionImage(kind: ReactionKind, active: Boolean): ImageVector = when (kind) {
    ReactionKind.Like -> if (active) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder
    ReactionKind.Save -> if (active) SaveFilled else SaveOutline
}

private val SaveFilled: ImageVector = bookmarkVector(
    name = "SaveFilled",
    path = "M17,3H7C5.9,3,5,3.9,5,5v16l7,-3l7,3V5C19,3.9,18.1,3,17,3z",
)

private val SaveOutline: ImageVector = bookmarkVector(
    name = "SaveOutline",
    path = "M17,3H7C5.9,3,5.01,3.9,5.01,5L5,21l7,-3l7,3V5C19,3.9,18.1,3,17,3z M17,18l-5,-2.18L7,18V5h10V18z",
)

private fun bookmarkVector(name: String, path: String): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        addPath(
            pathData = PathParser().parsePathString(path).toNodes(),
            fill = SolidColor(Color.Black),
        )
    }.build()
