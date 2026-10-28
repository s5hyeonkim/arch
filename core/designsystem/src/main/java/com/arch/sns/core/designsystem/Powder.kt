@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.arch.sns.core.designsystem

import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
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

val Newsreader = FontFamily(
    Font(R.font.newsreader, FontWeight.Normal, FontStyle.Normal, variationSettings = opsz(400, 48f)),
    Font(R.font.newsreader, FontWeight.Medium, FontStyle.Normal, variationSettings = opsz(500, 32f)),
    Font(R.font.newsreader_italic, FontWeight.Normal, FontStyle.Italic, variationSettings = opsz(400, 14f)),
    Font(R.font.newsreader_italic, FontWeight.Medium, FontStyle.Italic, variationSettings = opsz(500, 18f)),
)

val Manrope = FontFamily(
    Font(R.font.manrope, FontWeight.Normal, FontStyle.Normal, variationSettings = weightOnly(400)),
    Font(R.font.manrope, FontWeight.SemiBold, FontStyle.Normal, variationSettings = weightOnly(600)),
)

val PowderTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = Newsreader,
        fontWeight = FontWeight.Normal,
        fontSize = 48.sp,
        lineHeight = 56.sp,
        letterSpacing = (-0.02).em,
    ),
    displayMedium = TextStyle(
        fontFamily = Newsreader,
        fontWeight = FontWeight.Normal,
        fontSize = 34.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.015).em,
    ),
    headlineLarge = TextStyle(
        fontFamily = Newsreader,
        fontWeight = FontWeight.Normal,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.01).em,
    ),
    headlineMedium = TextStyle(
        fontFamily = Newsreader,
        fontWeight = FontWeight.Normal,
        fontSize = 24.sp,
        lineHeight = 32.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = Newsreader,
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        lineHeight = 28.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = Manrope,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.01.em,
    ),
    bodyLarge = TextStyle(
        fontFamily = Manrope,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 26.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = Manrope,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 22.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = Manrope,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = Manrope,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.05.em,
    ),
    labelSmall = TextStyle(
        fontFamily = Manrope,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.08.em,
    ),
)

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
    background = Powder.background,
    onBackground = Powder.onBackground,
    surface = Powder.surface,
    onSurface = Powder.onSurface,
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
)

internal val PowderDark = darkColorScheme(
    primary = Powder.inversePrimary,
    onPrimary = Powder.onPrimaryFixed,
    primaryContainer = Powder.primaryContainer,
    onPrimaryContainer = Powder.primaryFixed,
    secondary = Powder.secondaryFixedDim,
    onSecondary = Powder.onSecondaryFixed,
    secondaryContainer = Powder.onSecondaryFixedVariant,
    onSecondaryContainer = Powder.secondaryFixed,
    tertiary = Powder.tertiaryFixedDim,
    onTertiary = Powder.onTertiaryFixed,
    tertiaryContainer = Powder.tertiaryContainer,
    onTertiaryContainer = Powder.tertiaryFixed,
    error = Powder.errorContainer,
    onError = Powder.onErrorContainer,
    background = Powder.inverseSurface,
    onBackground = Powder.inverseOnSurface,
    surface = Powder.inverseSurface,
    onSurface = Powder.inverseOnSurface,
    surfaceVariant = Powder.onPrimaryFixed,
    onSurfaceVariant = Powder.primaryFixedDim,
    outline = Powder.outline,
    outlineVariant = Powder.onSurfaceVariant,
)

private fun opsz(weight: Int, opticalSize: Float) = FontVariation.Settings(
    FontVariation.weight(weight),
    FontVariation.Setting("opsz", opticalSize),
)

private fun weightOnly(weight: Int) = FontVariation.Settings(FontVariation.weight(weight))
