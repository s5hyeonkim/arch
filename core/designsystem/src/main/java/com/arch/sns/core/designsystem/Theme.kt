package com.arch.sns.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.TextStyle

@Composable
fun ArchTheme(
    // 다크 모드는 첫 출시 뒤에 켠다(명세 결정). 그때 isSystemInDarkTheme()로 바꾼다.
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) PowderDark else PowderLight,
        typography = PowderTypography,
    ) {
        CompositionLocalProvider(LocalTextStyle provides TextStyle(fontFamily = SansFamily)) {
            content()
        }
    }
}
