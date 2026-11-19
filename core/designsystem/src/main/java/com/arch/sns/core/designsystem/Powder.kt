package com.arch.sns.core.designsystem

import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

object Powder {
    val surface = Color(0xFFFBF9F6)
    val surfaceDim = Color(0xFFDBDAD7)
    val surfaceBright = Color(0xFFFBF9F6)
    val surfaceContainerLowest = Color(0xFFFFFFFF)
    val surfaceContainerLow = Color(0xFFF5F3F0)
    val surfaceContainer = Color(0xFFF0EEEB)
    val surfaceContainerHigh = Color(0xFFEAE8E5)
    val surfaceContainerHighest = Color(0xFFE4E2DF)
    val onSurface = Color(0xFF1B1C1A)
    val onSurfaceVariant = Color(0xFF47464B)
    val inverseSurface = Color(0xFF30312F)
    val inverseOnSurface = Color(0xFFF2F0ED)
    val outline = Color(0xFF77767B)
    val outlineVariant = Color(0xFFC8C5CB)
    val surfaceTint = Color(0xFF5F5E61)
    val primary = Color(0xFF000000)
    val onPrimary = Color(0xFFFFFFFF)
    val primaryContainer = Color(0xFF1B1B1E)
    val onPrimaryContainer = Color(0xFF858387)
    val inversePrimary = Color(0xFFC8C5CA)
    val secondary = Color(0xFF4D616B)
    val onSecondary = Color(0xFFFFFFFF)
    val secondaryContainer = Color(0xFFCDE3EF)
    val onSecondaryContainer = Color(0xFF516670)
    val tertiary = Color(0xFF000000)
    val onTertiary = Color(0xFFFFFFFF)
    val tertiaryContainer = Color(0xFF261819)
    val onTertiaryContainer = Color(0xFF957E80)

    // 디자인 시스템 Foundations(2026-11-04): 바탕은 Cloud Dancer, 글자·선은 Deep Charcoal.
    val ground = Color(0xFFF0EEEB)
    val milk = Color(0xFFF8F7F5)
    val ink = Color(0xFF18181B)
    val iceMelt = Color(0xFFCCE2EE)
    val raindropsOnRoses = Color(0xFFF2D7D9)

    // 확장 파스텔(키워드·태그 구분). Nimbus Cloud는 구분용이 아니라 고스트 외곽선·빈 자리용.
    val lemonIcing = Color(0xFFF8F1C8)
    val peachDust = Color(0xFFF5D8C6)
    val almostAqua = Color(0xFFC8DCC8)
    val orchidTint = Color(0xFFDED7E2)
    val nimbusCloud = Color(0xFFD6D8DB)

    /** 키워드 색 차례. 같은 키워드는 늘 같은 색([keywordTint]). 10색(2026-11-10, [KeywordPalette]). */
    val keywordTints get() = KeywordPalette.colors

    /** 좋아요·담기를 누른 상태의 색(2026-11-04): 하트는 빨강, 담기는 초록. */
    val liked = Color(0xFFE5383B)
    val saved = Color(0xFF1F8A4C)
    val error = Color(0xFFBA1A1A)
    val onError = Color(0xFFFFFFFF)
    val errorContainer = Color(0xFFFFDAD6)
    val onErrorContainer = Color(0xFF93000A)
    val primaryFixed = Color(0xFFE4E1E6)
    val primaryFixedDim = Color(0xFFC8C5CA)
    val onPrimaryFixed = Color(0xFF1B1B1E)
    val onPrimaryFixedVariant = Color(0xFF47464A)
    val secondaryFixed = Color(0xFFD0E6F2)
    val secondaryFixedDim = Color(0xFFB4CAD6)
    val onSecondaryFixed = Color(0xFF081E27)
    val onSecondaryFixedVariant = Color(0xFF354A53)
    val tertiaryFixed = Color(0xFFF7DCDE)
    val tertiaryFixedDim = Color(0xFFDAC0C2)
    val onTertiaryFixed = Color(0xFF261819)
    val onTertiaryFixedVariant = Color(0xFF554244)
    val background = Color(0xFFFBF9F6)
    val onBackground = Color(0xFF1B1C1A)

    val radiusSm = 4.dp
    val radius = 8.dp
    val radiusMd = 12.dp
    val radiusLg = 16.dp
    val radiusXl = 24.dp

    val gutter = 20.dp
    val gutterMobile = 12.dp
    val margin = 40.dp
    val marginMobile = 20.dp
    val spaceXs = 4.dp
    val spaceSm = 8.dp
    val spaceMd = 16.dp
    val spaceLg = 24.dp
    val spaceXl = 40.dp
    val space2xl = 64.dp
}

val PowderTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = SerifFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 48.sp,
        lineHeight = 56.sp,
        letterSpacing = (-0.02).em,
    ),
    displayMedium = TextStyle(
        fontFamily = SerifFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 34.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.015).em,
    ),
    headlineLarge = TextStyle(
        fontFamily = SerifFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.01).em,
    ),
    headlineMedium = TextStyle(
        fontFamily = SerifFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 24.sp,
        lineHeight = 32.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = SerifFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        lineHeight = 28.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.01.em,
    ),
    bodyLarge = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 26.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 22.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.05.em,
    ),
    labelSmall = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.08.em,
    ),
)

/**
 * 키워드마다 고정된 파스텔(연결 화면의 종류 색과 같다, 2026-11-10). 앞뒤 공백과 앞의 `@`는 무시한다.
 * 위에 얹는 글자는 [Powder.ink]로(테마와 상관없이 파스텔 위는 늘 먹색).
 */
fun keywordTint(keyword: String): Color = KeywordPalette.color(keyword.trim().removePrefix("@"))

internal val PowderLight = lightColorScheme(
    primary = Powder.primary,
    onPrimary = Powder.onPrimary,
    primaryContainer = Powder.primaryContainer,
    onPrimaryContainer = Powder.onPrimaryContainer,
    inversePrimary = Powder.inversePrimary,
    secondary = Powder.secondary,
    onSecondary = Powder.onSecondary,
    secondaryContainer = Powder.secondaryContainer,
    onSecondaryContainer = Powder.onSecondaryContainer,
    tertiary = Powder.tertiary,
    onTertiary = Powder.onTertiary,
    tertiaryContainer = Powder.tertiaryContainer,
    onTertiaryContainer = Powder.onTertiaryContainer,
    error = Powder.error,
    onError = Powder.onError,
    errorContainer = Powder.errorContainer,
    onErrorContainer = Powder.onErrorContainer,
    // 앱 바탕은 #FBF9F6(2026-11-04: #F0EEEB는 너무 어두워 되돌림). 글자는 먹색.
    background = Powder.background,
    onBackground = Powder.ink,
    surface = Powder.surface,
    onSurface = Powder.ink,
    surfaceVariant = Powder.surfaceContainerHighest,
    onSurfaceVariant = Powder.onSurfaceVariant,
    inverseSurface = Powder.inverseSurface,
    inverseOnSurface = Powder.inverseOnSurface,
    outline = Powder.outline,
    outlineVariant = Powder.outlineVariant,
    surfaceTint = Powder.surfaceTint,
    surfaceDim = Powder.surfaceDim,
    surfaceBright = Powder.surfaceBright,
    surfaceContainerLowest = Powder.surfaceContainerLowest,
    surfaceContainerLow = Powder.surfaceContainerLow,
    surfaceContainer = Powder.surfaceContainer,
    surfaceContainerHigh = Powder.surfaceContainerHigh,
    surfaceContainerHighest = Powder.surfaceContainerHighest,
    primaryFixed = Powder.primaryFixed,
    primaryFixedDim = Powder.primaryFixedDim,
    onPrimaryFixed = Powder.onPrimaryFixed,
    onPrimaryFixedVariant = Powder.onPrimaryFixedVariant,
    secondaryFixed = Powder.secondaryFixed,
    secondaryFixedDim = Powder.secondaryFixedDim,
    onSecondaryFixed = Powder.onSecondaryFixed,
    onSecondaryFixedVariant = Powder.onSecondaryFixedVariant,
    tertiaryFixed = Powder.tertiaryFixed,
    tertiaryFixedDim = Powder.tertiaryFixedDim,
    onTertiaryFixed = Powder.onTertiaryFixed,
    onTertiaryFixedVariant = Powder.onTertiaryFixedVariant,
)

/** 다크(2026-11-18): 브랜드 밤하늘·별빛·하늘색 강조. 연결 캔버스와 같은 계열. */
internal val PowderDark = darkColorScheme(
    primary = ArchColors.accent,
    onPrimary = ArchColors.accentInk,
    primaryContainer = Color(0xFF24304A),
    onPrimaryContainer = ArchColors.starlight,
    inversePrimary = ArchColors.accentGlow,
    secondary = ArchColors.accentGlow,
    onSecondary = ArchColors.sky,
    secondaryContainer = Color(0xFF1C243C),
    onSecondaryContainer = ArchColors.accent,
    tertiary = ArchColors.starGold,
    onTertiary = ArchColors.sky,
    tertiaryContainer = Color(0xFF3A3220),
    onTertiaryContainer = ArchColors.starGold,
    error = Color(0xFFE8908A),
    onError = ArchColors.sky,
    errorContainer = Color(0xFF5C1F1F),
    onErrorContainer = Color(0xFFFFDAD6),
    background = ArchColors.sky,
    onBackground = ArchColors.starlight,
    surface = Color(0xFF12192C),
    onSurface = ArchColors.starlight,
    surfaceVariant = Color(0xFF1C243C),
    onSurfaceVariant = ArchColors.mist,
    inverseSurface = ArchColors.paper,
    inverseOnSurface = ArchColors.ink,
    outline = Color(0xFF5A6580),
    outlineVariant = Color(0xFF2A334C),
    surfaceTint = ArchColors.accentGlow,
    surfaceDim = ArchColors.skyEdge,
    surfaceBright = Color(0xFF1C243C),
    surfaceContainerLowest = ArchColors.skyEdge,
    surfaceContainerLow = ArchColors.sky,
    surfaceContainer = Color(0xFF161D32),
    surfaceContainerHigh = Color(0xFF1C243C),
    surfaceContainerHighest = Color(0xFF24304A),
)
