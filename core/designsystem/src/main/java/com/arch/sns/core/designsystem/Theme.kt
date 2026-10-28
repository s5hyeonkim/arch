package com.arch.sns.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.TextStyle

@Composable
fun ArchTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) PowderDark else PowderLight,
        typography = PowderTypography,
    ) {
        CompositionLocalProvider(LocalTextStyle provides TextStyle(fontFamily = Manrope)) {
            content()
        }
    }
}
