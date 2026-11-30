package com.arch.sns.feature.graph

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.PathSizing
import com.arch.sns.core.domain.graph.RecordPath

/**
 * 아래 검색·손잡이·빠른 기록 추가(2026-11-19·30).
 * **아래로 쓸면** 검색이 바로 손잡이로 바뀌고, **손잡이를 위로 쓸거나 누르면** 다시 검색.
 * 모든 보기(궤도·표·타임라인·달력·장소) 공통. 큰 찾기 버튼 없음.
 */
@Composable
internal fun BoxScope.PathSearchStrip(
    graph: ConnectionGraph,
    items: List<RecordPath.Group>,
    query: String?,
    home: Boolean,
    tableOn: Boolean,
    omniHidden: Boolean,
    spec: PathSizing.Spec,
    actions: PathActions,
    onNewRecord: (String?, String?) -> Unit,
) {
    val density = LocalDensity.current
    Column(
        Modifier
            .align(Alignment.BottomCenter)
            .zIndex(8f)
            .widthIn(max = spec.barMax.dp)
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, bottom = if (omniHidden) 8.dp else spec.searchBottom(tableOn).dp),
    ) {
        if (home && !tableOn && !omniHidden) {
            // 최근 만든 기록 4개 · 상위 표시 · 같은 기록 추가(2026-11-30).
            QuickChips(
                RecordPath.quickRecords(graph),
                onAddSame = { id -> onNewRecord(id, null) },
                modifier = Modifier.padding(bottom = 10.dp),
            )
        }
        // 검색 ↔ 손잡이 바로 교체(2026-11-23). 큰 찾기 버튼 없음 · 위로 쓸면 검색.
        AnimatedContent(
            targetState = omniHidden,
            transitionSpec = {
                fadeIn(tween(120, easing = FastOutSlowInEasing)) togetherWith
                    fadeOut(tween(90, easing = FastOutSlowInEasing))
            },
            label = "omniSwap",
        ) { hidden ->
            if (hidden) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .semantics { contentDescription = "검색 보이기, 위로 쓸거나 누르기" }
                        .clickable { actions.setOmniHidden(false) }
                        .pointerInput(Unit) {
                            var dy = 0f
                            detectVerticalDragGestures(
                                onDragStart = { dy = 0f },
                                onDragEnd = {
                                    if (dy < -with(density) { 16.dp.toPx() }) actions.setOmniHidden(false)
                                },
                            ) { change, d ->
                                dy += d
                                change.consume()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .width(36.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Glass.copy(alpha = 0.45f)),
                    )
                }
            } else {
                Box(
                    Modifier.pointerInput(Unit) {
                        var dy = 0f
                        detectVerticalDragGestures(
                            onDragStart = { dy = 0f },
                            onDragEnd = {
                                if (dy > with(density) { 36.dp.toPx() }) actions.setOmniHidden(true)
                            },
                        ) { change, d ->
                            dy += d
                            if (d > 0) change.consume()
                        }
                    },
                ) {
                    PathSearchBar(query.orEmpty(), actions.pathSearch) {
                        val t = it.trim()
                        val first = items.firstOrNull()
                        if (first != null) actions.go(first.latest.id) else if (t.isNotEmpty()) onNewRecord(null, t)
                    }
                }
            }
        }
    }
}
