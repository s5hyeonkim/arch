package com.arch.sns.feature.graph

import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.PathSizing
import com.arch.sns.core.domain.graph.RecordPath
import com.arch.sns.core.domain.graph.StatsScope

/**
 * 길 찾기 위쪽 머리·경로·도구(2026-11-17).
 * 여백·개수는 [PathSizing.Spec]만 본다.
 */
@Composable
internal fun BoxScope.PathHomeChrome(
    state: GraphUiState,
    author: String,
    graph: ConnectionGraph,
    spec: PathSizing.Spec,
    tableOn: Boolean,
    mode: PathMode,
    showMap: Boolean = false,
    showTable: Boolean = true,
    onFull: () -> Unit,
    actions: PathActions,
) {
    // 표 한 장 전체보기: 머리·최근을 숨기고 도구만(2026-11-18). 앱 상단 바 전체 화면과 별개.
    val tableFull = state.pathTable && state.pathTableFull
    // 머리 오른쪽 여백 = 실제 도구 줄 폭 + 8dp(2026-11-19). 예전엔 도구 4개 자리(164dp)를 고정으로 비워 이름이 일찍 잘렸다.
    var toolsW by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val toolsDp = with(androidx.compose.ui.platform.LocalDensity.current) { toolsW.toDp() }
    if (!tableFull) {
        HomeHead(state, author, Modifier.padding(start = 20.dp, top = 18.dp, end = toolsDp + spec.chromePad.dp + 8.dp))
        // 표 모드: 최근 기록 숨김(2026-11-17).
        if (!tableOn) {
            RecentRow(
                RecordPath.recent(graph, spec.recentCount),
                actions.go,
                slots = spec.recentCount,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = PathSizing.Vert.RECENT_TOP.dp)
                    .widthIn(max = spec.barMax.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
            )
        }
    }
    // 보기 전환, 지도. 표 모드에서는 앱 전체 화면 버튼 없음(표 머리 버튼으로, 2026-11-18).
    Row(
        Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = spec.chromePad.dp)
            .onSizeChanged { toolsW = it.width },
        horizontalArrangement = Arrangement.spacedBy(PathSizing.Vert.TOOL_GAP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ViewModeButton(mode, actions.setView, showMap = showMap, showTable = showTable)
        IconButton(GraphIcons.Map, "전체 지도", onClick = actions.openMap)
        if (mode != PathMode.Table) {
            IconButton(
                if (state.immersive) GraphIcons.Shrink else GraphIcons.Fit,
                if (state.immersive) "전체 화면 끄기" else "전체 화면",
                onClick = onFull,
            )
        }
    }
}

@Composable
internal fun PathNavChrome(
    graph: ConnectionGraph,
    inst: GraphBlock?,
    query: String?,
    group: RecordPath.Group?,
    spec: PathSizing.Spec,
    tableOn: Boolean,
    pathTable: Boolean,
    pathTableFull: Boolean = false,
    mode: PathMode,
    showMap: Boolean = false,
    showTable: Boolean = true,
    immersive: Boolean,
    onFull: () -> Unit,
    onNewRecord: (String?, String?) -> Unit,
    actions: PathActions,
) {
    val chromePad = spec.chromePad.dp
    val wide = spec.wide
    // 표 한 장 전체보기: 경로·날짜 숨기고 도구만 오른쪽(2026-11-18).
    val tableFull = pathTable && pathTableFull
    Row(
        Modifier.fillMaxWidth().padding(start = chromePad, end = chromePad, top = 12.dp),
        horizontalArrangement = if (tableFull) Arrangement.End else Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!tableFull) {
            Crumbs(
                // 상위·집 = 트리 점프(뒤로가기가 다시 하위로 안 내려감, 2026-11-19).
                graph, inst, query, onGo = actions.jump, onHome = actions.pathHome,
                Modifier.weight(1f).padding(end = 8.dp),
                large = wide,
                // 표만 회차 고르기. 타임라인은 최근 회차 고정(2026-11-18). 언제 고치기는 편집·회차 줄에(2026-11-19).
                afterNow = if (pathTable && inst != null && query == null && group != null) {
                    { CrumbDateDrop(group.instances, inst, actions.pickInstance, large = wide) }
                } else if (mode == PathMode.Timeline && inst != null && query == null && group != null) {
                    { CrumbDateDrop(listOf(group.latest), group.latest, {}, large = wide) }
                } else null,
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(PathSizing.Vert.TOOL_GAP.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PathToolButtons(
                inst = inst,
                query = query,
                mode = mode,
                showMap = showMap,
                showTable = showTable,
                immersive = immersive,
                onBolt = { inst?.let { onNewRecord(it.id, null) } },
                onView = actions.setView,
                onMap = actions.openMap,
                onStats = { id, scope -> actions.openStats(id, scope) },
                onFull = onFull,
                showStats = inst != null && query == null && com.arch.sns.core.domain.graph.stats.PathStats.worthOpening(graph, inst),
                childrenEmpty = inst?.let { com.arch.sns.core.domain.graph.stats.PathStats.descendants(graph, it).isEmpty() } == true,
                compact = !wide,
            )
        }
    }
}

/** 길 찾기 도구: 빠른 기록·보기·지도·통계·전체 화면. 표 모드에서는 앱 전체 화면 없음(표 머리 버튼, 2026-11-18). */
@Composable
internal fun PathToolButtons(
    inst: GraphBlock?,
    query: String?,
    mode: PathMode,
    showMap: Boolean = false,
    showTable: Boolean = true,
    immersive: Boolean,
    onBolt: () -> Unit,
    onView: (PathMode) -> Unit,
    onMap: () -> Unit,
    onStats: (String, StatsScope) -> Unit,
    onFull: () -> Unit,
    showStats: Boolean = true,
    childrenEmpty: Boolean,
    /** 폰(2026-11-18): 좁은 줄에 버튼이 많아 지도·통계·전체 화면은 `⋯` 하나로 묶는다. 보기와 번개만 밖에. */
    compact: Boolean = false,
) {
    if (inst != null && query == null) {
        BoltButton("같은 기록 바로 추가", onClick = onBolt)
    }
    ViewModeButton(mode, onView, showMap = showMap, showTable = showTable)
    if (compact) {
        var more by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        // 전체 화면은 ⋯ 밖(2026-11-19): “버튼이 사라졌다”를 줄임. 표 모드는 표 머리 버튼만.
        if (mode != PathMode.Table) {
            IconButton(
                if (immersive) GraphIcons.Shrink else GraphIcons.Fit,
                if (immersive) "전체 화면 끄기" else "전체 화면",
                onClick = onFull,
            )
        }
        androidx.compose.foundation.layout.Box {
            IconButton(GraphIcons.More, "더 보기") { more = true }
            androidx.compose.material3.DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                @Composable
                fun Item(icon: ImageVector, label: String, onClick: () -> Unit) = androidx.compose.material3.DropdownMenuItem(
                    text = { androidx.compose.material3.Text(label, fontSize = 13.sp) },
                    leadingIcon = { androidx.compose.material3.Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = { more = false; onClick() },
                )
                Item(GraphIcons.Map, "전체 지도", onMap)
                if (showStats && inst != null && query == null) Item(GraphIcons.Chart, "통계") { onStats(inst.id, if (childrenEmpty) StatsScope.Same else StatsScope.Children) }
            }
        }
        return
    }
    IconButton(GraphIcons.Map, "전체 지도", onClick = onMap)
    if (showStats && inst != null && query == null) {
        IconButton(GraphIcons.Chart, "통계") {
            onStats(inst.id, if (childrenEmpty) StatsScope.Same else StatsScope.Children)
        }
    }
    if (mode != PathMode.Table) {
        IconButton(if (immersive) GraphIcons.Shrink else GraphIcons.Fit, if (immersive) "전체 화면 끄기" else "전체 화면", onClick = onFull)
    }
}
