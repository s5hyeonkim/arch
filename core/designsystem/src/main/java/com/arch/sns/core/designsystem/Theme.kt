package com.arch.sns.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.text.TextStyle

private val PowderShapes = Shapes(
    extraSmall = RoundedCornerShape(Powder.radiusSm),
    small = RoundedCornerShape(Powder.radius),
    medium = RoundedCornerShape(Powder.radiusMd),
    large = RoundedCornerShape(Powder.radiusLg),
    extraLarge = RoundedCornerShape(Powder.radiusXl),
)

@Composable
fun ArchTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val paper = if (darkTheme) ArchPaperDark else ArchPaperLight
    // 생성자·비컴포즈에서도 ArchPaper.* 로 읽게 맞춤. Compose는 LocalArchPaper.
    SideEffect { ArchPaper.dark = darkTheme }
    ArchPaper.dark = darkTheme
    MaterialTheme(
        colorScheme = if (darkTheme) PowderDark else PowderLight,
        typography = PowderTypography,
        shapes = PowderShapes,
    ) {
        CompositionLocalProvider(
            LocalTextStyle provides TextStyle(fontFamily = SansFamily),
            LocalArchSpacing provides ArchSpacing(),
            LocalArchPaper provides paper,
            LocalReactionColors provides ReactionColors(),
        ) {
            content()
        }
    }
}
