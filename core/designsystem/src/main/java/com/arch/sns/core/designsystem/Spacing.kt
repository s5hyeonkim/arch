package com.arch.sns.core.designsystem

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp

/**
 * 간격 토큰. [ArchTheme]이 [LocalArchSpacing]으로 제공한다.
 * 화면은 Powder.space*를 직접 읽지 않고 이 Local만 쓴다.
 */
data class ArchSpacing(
    val xs: Dp = Powder.spaceXs,
    val sm: Dp = Powder.spaceSm,
    val md: Dp = Powder.spaceMd,
    val lg: Dp = Powder.spaceLg,
    val xl: Dp = Powder.spaceXl,
    val xxl: Dp = Powder.space2xl,
    val gutter: Dp = Powder.gutterMobile,
    val margin: Dp = Powder.marginMobile,
)

val LocalArchSpacing = staticCompositionLocalOf { ArchSpacing() }
