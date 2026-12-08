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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
    // 보기 전환(지도 포함). 시네마 오른쪽, 맨 끝(12-04). `⋯`는 없앰: 전체 화면은 상단 바를 위로 밀기.
    Row(
        Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = spec.chromePad.dp)
            .onSizeChanged { toolsW = it.width },
        horizontalArrangement = Arrangement.spacedBy(PathSizing.Vert.TOOL_GAP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 스킨·샵은 향후 업데이트(2026-11-23). 스킨 고르기는 앱 설정(12-04).
        if (GraphFeatures.skinShop) ShopButton(actions.openShop)
        val showCinema = remember(graph, state.pathCur) {
            com.arch.sns.core.domain.graph.RecordCinema.playlist(graph, state.pathInstBlock).isNotEmpty()
        }
        IconButton(GraphIcons.Cup, "밸런스 게임", onClick = actions.openTournament)
        if (showCinema) IconButton(GraphIcons.Play, "시네마", onClick = actions.openCinema)
        // 처음 화면 통계(12-08): 분류로 모아 보는 통계. 기록이 있을 때만.
        if (graph.blocks.isNotEmpty()) IconButton(GraphIcons.Chart, "분류 통계", onClick = actions.openKindStats)
        ViewModeButton(mode, actions.setView, showMap = showMap, showTable = showTable)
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
    pathTableAll: Boolean = false,
    mode: PathMode,
    showMap: Boolean = false,
    showTable: Boolean = true,
    // `⋯`를 없애며(12-04) 안 쓰게 됨. 부르는 쪽(PathView)은 다른 작업 중이라 자리만 남긴다.
    @Suppress("UNUSED_PARAMETER") immersive: Boolean = false,
    @Suppress("UNUSED_PARAMETER") skin: com.arch.sns.core.domain.graph.UiSkin = com.arch.sns.core.domain.graph.UiSkin.Default,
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
                // 표만 회차 고르기(+전체). 타임라인은 최근 회차 고정(2026-11-18·20).
                afterNow = if (pathTable && inst != null && query == null && group != null) {
                    {
                        CrumbDateDrop(
                            group.instances, inst, actions.pickInstance, large = wide,
                            allSelected = pathTableAll,
                            onPickAll = actions.pickTableAll,
                        )
                    }
                } else if ((mode == PathMode.Timeline || mode == PathMode.Calendar) && inst != null && query == null && group != null) {
                    { CrumbDateDrop(listOf(group.latest), group.latest, {}, large = wide) }
                } else null,
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(PathSizing.Vert.TOOL_GAP.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val showCinema = remember(graph, inst?.id) {
                com.arch.sns.core.domain.graph.RecordCinema.playlist(graph, inst).isNotEmpty()
            }
            PathToolButtons(
                inst = inst,
                query = query,
                mode = mode,
                showMap = showMap,
                showTable = showTable,
                onShop = actions.openShop,
                onBolt = { inst?.let { onNewRecord(it.id, null) } },
                onView = actions.setView,
                onCinema = actions.openCinema,
                showCinema = showCinema,
                onTournament = actions.openTournament,
                onStats = { id, scope -> actions.openStats(id, scope) },
                showStats = inst != null && query == null && com.arch.sns.core.domain.graph.stats.PathStats.worthOpening(graph, inst),
                childrenEmpty = inst?.let { com.arch.sns.core.domain.graph.stats.PathStats.descendants(graph, it).isEmpty() } == true,
                showSort = mode == PathMode.Orbit && inst != null && query == null,
            )
        }
    }
}

/**
 * 길 찾기 도구(12-04): 빠른 기록, 시네마, 통계, 보기 전환(맨 오른쪽). `⋯`는 없앰.
 * 전체 화면은 상단 바를 위로 밀기, 스킨은 앱 설정.
 */
@Composable
internal fun PathToolButtons(
    inst: GraphBlock?,
    query: String?,
    mode: PathMode,
    showMap: Boolean = false,
    showTable: Boolean = true,
    onShop: () -> Unit = {},
    onBolt: () -> Unit,
    onView: (PathMode) -> Unit,
    onCinema: () -> Unit = {},
    showCinema: Boolean = false,
    onTournament: () -> Unit = {},
    onStats: (String, StatsScope) -> Unit,
    showStats: Boolean = true,
    childrenEmpty: Boolean,
    /** 궤도 정렬 기호(12-07): 궤도, 기록 안에서만. */
    showSort: Boolean = false,
) {
    // 궤도(다이어리 한 쪽 포함)는 구슬·테이프 옆 번개 배지로 옮김(2026-11-30). 표·타임라인·달력·장소는 구슬이 없어 도구 줄에.
    if (inst != null && query == null && mode != PathMode.Orbit) {
        BoltButton("같은 기록 바로 추가", onClick = onBolt)
    }
    if (GraphFeatures.skinShop) ShopButton(onShop)
    IconButton(GraphIcons.Cup, "밸런스 게임", onClick = onTournament)
    if (showCinema) IconButton(GraphIcons.Play, "시네마", onClick = onCinema)
    if (showStats && inst != null && query == null) {
        IconButton(GraphIcons.Chart, "통계") {
            onStats(inst.id, if (childrenEmpty) StatsScope.Same else StatsScope.Children)
        }
    }
    if (showSort) OrbitSortButton()
    ViewModeButton(mode, onView, showMap = showMap, showTable = showTable)
}

