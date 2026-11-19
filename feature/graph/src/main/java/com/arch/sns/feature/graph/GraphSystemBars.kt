package com.arch.sns.feature.graph

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat

/**
 * 종이 전체 화면(편집·상세 페이지 등, 2026-11-17).
 * edge-to-edge에서 `statusBarsPadding`만 쓰면 카메라 홀 뒤로 길 찾기 밤하늘이 비친다.
 * 바탕색을 먼저 깔고, 시스템 아이콘은 종이 테마에 맞춤(다크면 밝게).
 */
@Composable
internal fun LightPageHost(
    color: Color,
    modifier: Modifier = Modifier,
    zIndex: Float = 0f,
    ime: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    LightPageSystemBars()
    Box(
        modifier
            .then(if (zIndex != 0f) Modifier.zIndex(zIndex) else Modifier)
            .fillMaxSize()
            .background(color),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .then(if (ime) Modifier.imePadding() else Modifier),
            content = content,
        )
    }
}

/** 종이 화면용 상태바·내비 아이콘. 라이트=어둡게, 다크=밝게. 떠나면 되돌린다. */
@Composable
internal fun LightPageSystemBars() {
    val view = LocalView.current
    val lightIcons = !isSystemInDarkTheme()
    DisposableEffect(lightIcons) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val lightStatus = controller?.isAppearanceLightStatusBars
        val lightNav = controller?.isAppearanceLightNavigationBars
        controller?.isAppearanceLightStatusBars = lightIcons
        controller?.isAppearanceLightNavigationBars = lightIcons
        onDispose {
            lightStatus?.let { controller?.isAppearanceLightStatusBars = it }
            lightNav?.let { controller?.isAppearanceLightNavigationBars = it }
        }
    }
}
