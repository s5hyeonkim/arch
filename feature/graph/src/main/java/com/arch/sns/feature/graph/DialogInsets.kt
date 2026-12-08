package com.arch.sns.feature.graph

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

/**
 * 전체 화면 창(Dialog) 안의 시스템 바 여백(2026-12-08).
 *
 * 창 안에서 `statusBarsPadding()`·`WindowInsets`를 읽으면 창이 막 붙은 첫 프레임에는 값이 0이고 조금 뒤에 들어온다.
 * 그래서 화면이 상단 바 아래로 들어갔다가 내려오는 **두 번 움직임**이 생겼다(밸런스 게임, 통계).
 * 창을 열기 **전**(이미 값이 있는 앱 화면)에서 읽어 [ProvideDialogBars]로 넘기고, 창 안에서는 [LocalDialogBars]만 쓴다.
 */
internal val LocalDialogBars = staticCompositionLocalOf { PaddingValues() }

/** 앱 화면의 시스템 바(숨김과 상관없는 높이)와 화면 홈. Dialog를 열기 전에 부른다. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun appBars(): PaddingValues = WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout).asPaddingValues()

@Composable
internal fun ProvideDialogBars(bars: PaddingValues, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalDialogBars provides bars, content = content)

/** 창 안 위 여백(`statusBarsPadding` 대신). */
@Composable
internal fun Modifier.dialogStatusBars(): Modifier = padding(top = LocalDialogBars.current.calculateTopPadding())

/** 창 안 아래 여백(`navigationBarsPadding` 대신). */
@Composable
internal fun Modifier.dialogNavBars(): Modifier = padding(bottom = LocalDialogBars.current.calculateBottomPadding())

/** 창 안 사방 여백. */
@Composable
internal fun Modifier.dialogBars(): Modifier = padding(LocalDialogBars.current)
