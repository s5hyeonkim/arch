package com.arch.sns.feature.graph

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import com.arch.sns.core.domain.graph.PathSizing

/**
 * 길 찾기·지도·통계가 같은 [PathSizing.Spec]을 쓰게 한다(2026-11-17).
 * GraphScreen의 BoxWithConstraints에서 한 번 넣고, 지도 버튼 등은 [LocalPathSpec]만 읽는다.
 * PathView 칸 폭이 있으면 궤도 수치는 칸으로, **wide·항목 높이**는 화면 Spec을 유지(두 칸에서 항목이 사라지지 않게).
 */
internal val LocalPathSpec = staticCompositionLocalOf<PathSizing.Spec?> { null }

@Composable
internal fun pathSpecOrCompute(width: Dp? = null, height: Dp? = null): PathSizing.Spec {
    val screen = LocalPathSpec.current
    if (width != null && height != null) {
        val pane = remember(width, height) { PathSizing.of(width.value, height.value) }
        if (screen == null) return pane
        return remember(screen, pane) { screen.forPathPane(pane) }
    }
    screen?.let { return it }
    val cfg = LocalConfiguration.current
    val w = cfg.screenWidthDp.toFloat()
    val h = cfg.screenHeightDp.toFloat()
    return remember(w, h) { PathSizing.of(w, h) }
}

@Composable
internal fun ProvidePathSpec(widthDp: Float, heightDp: Float, content: @Composable () -> Unit) {
    val spec = remember(widthDp, heightDp) { PathSizing.of(widthDp, heightDp) }
    CompositionLocalProvider(LocalPathSpec provides spec, content = content)
}
