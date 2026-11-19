package com.arch.sns.feature.graph

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.PathSizing
import com.arch.sns.core.domain.graph.RecordPath

/**
 * 아래 검색·손잡이·바로 쓰기 칩(2026-11-19).
 * 표보다 위(zIndex). 쓸어내리기·손잡이로 숨김/표시.
 * 숨김일 때 막대만 두지 않고 찾기 기호+글로 “사라진 검색”을 드러낸다.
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
    onNewKeyword: (String) -> Unit,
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
            .padding(start = 12.dp, end = 12.dp, bottom = spec.searchBottom(tableOn).dp),
    ) {
        if (home && !tableOn && !omniHidden) {
            QuickChips(RecordPath.quickKeywords(graph), onNewKeyword, Modifier.padding(bottom = 10.dp))
        }
        AnimatedVisibility(
            visible = !omniHidden,
            enter = slideInVertically(tween(320, easing = FastOutSlowInEasing)) { it } +
                fadeIn(tween(280, easing = LinearOutSlowInEasing)),
            exit = slideOutVertically(tween(280, easing = FastOutLinearInEasing)) { it } +
                fadeOut(tween(200, easing = FastOutLinearInEasing)),
        ) {
            Box(
                Modifier.pointerInput(Unit) {
                    var dy = 0f
                    detectVerticalDragGestures(
                        onDragStart = { dy = 0f },
                        onDragEnd = { if (dy > with(density) { 36.dp.toPx() }) actions.setOmniHidden(true) },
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
        AnimatedVisibility(
            visible = omniHidden,
            enter = fadeIn(tween(220, delayMillis = 90, easing = LinearOutSlowInEasing)) +
                slideInVertically(tween(260, delayMillis = 40, easing = FastOutSlowInEasing)) { it / 2 },
            exit = fadeOut(tween(100, easing = FastOutLinearInEasing)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clickable { actions.setOmniHidden(false) }
                    .semantics { contentDescription = "기록하거나 찾기 보이기" }
                    .pointerInput(Unit) {
                        var dy = 0f
                        detectVerticalDragGestures(
                            onDragStart = { dy = 0f },
                            onDragEnd = { if (dy < -with(density) { 20.dp.toPx() }) actions.setOmniHidden(false) },
                        ) { change, d ->
                            dy += d
                            change.consume()
                        }
                    },
                contentAlignment = Alignment.BottomCenter,
            ) {
                androidx.compose.foundation.layout.Row(
                    Modifier
                        .padding(bottom = 6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Glass.copy(alpha = 0.22f))
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Icon(
                        GraphIcons.Search,
                        contentDescription = null,
                        tint = GraphColors.label.copy(alpha = 0.9f),
                        modifier = Modifier.size(15.dp),
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.size(6.dp))
                    androidx.compose.material3.Text(
                        "찾기",
                        color = GraphColors.label.copy(alpha = 0.9f),
                        fontSize = 12.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.size(8.dp))
                    Box(
                        Modifier
                            .size(width = 28.dp, height = 4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Glass.copy(alpha = 0.7f)),
                    )
                }
            }
        }
    }
}
