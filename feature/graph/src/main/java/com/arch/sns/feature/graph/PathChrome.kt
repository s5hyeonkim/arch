package com.arch.sns.feature.graph

import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.mutableStateOf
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
    // 보기 전환(지도 포함). 전체 화면은 `⋯`(2026-11-24).
    Row(
        Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = spec.chromePad.dp)
            .onSizeChanged { toolsW = it.width },
        horizontalArrangement = Arrangement.spacedBy(PathSizing.Vert.TOOL_GAP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 스킨·샵은 향후 업데이트(2026-11-23).
        // 스킨 고르기는 `⋮` 안 `스킨 설정`(2026-11-30).
        if (GraphFeatures.skinShop) ShopButton(actions.openShop)
        ViewModeButton(mode, actions.setView, showMap = showMap, showTable = showTable)
        val showCinema = remember(graph, state.pathCur) {
            com.arch.sns.core.domain.graph.RecordCinema.playlist(graph, state.pathInstBlock).isNotEmpty()
        }
        if (showCinema) IconButton(GraphIcons.Play, "시네마", onClick = actions.openCinema)
        PathMoreMenu(
            immersive = state.immersive,
            onToggleImmersive = actions.toggleImmersive,
            skin = if (GraphFeatures.skins) state.uiSkin.id else null,
            onSkin = actions.setSkin,
        )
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
    immersive: Boolean = false,
    skin: com.arch.sns.core.domain.graph.UiSkin = com.arch.sns.core.domain.graph.UiSkin.Default,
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
                immersive = immersive,
                skin = skin,
                onSkin = actions.setSkin,
                onShop = actions.openShop,
                onBolt = { inst?.let { onNewRecord(it.id, null) } },
                onView = actions.setView,
                onCinema = actions.openCinema,
                showCinema = showCinema,
                onToggleImmersive = actions.toggleImmersive,
                onStats = { id, scope -> actions.openStats(id, scope) },
                showStats = inst != null && query == null && com.arch.sns.core.domain.graph.stats.PathStats.worthOpening(graph, inst),
                childrenEmpty = inst?.let { com.arch.sns.core.domain.graph.stats.PathStats.descendants(graph, it).isEmpty() } == true,
                compact = !wide,
            )
        }
    }
}

/** 길 찾기 도구: 빠른 기록·보기·통계. 지도는 보기 드롭, 전체 화면은 `⋯`(2026-11-24). */
@Composable
internal fun PathToolButtons(
    inst: GraphBlock?,
    query: String?,
    mode: PathMode,
    showMap: Boolean = false,
    showTable: Boolean = true,
    immersive: Boolean = false,
    skin: com.arch.sns.core.domain.graph.UiSkin = com.arch.sns.core.domain.graph.UiSkin.Default,
    onSkin: (com.arch.sns.core.domain.graph.UiSkinId) -> Unit = {},
    onShop: () -> Unit = {},
    onBolt: () -> Unit,
    onView: (PathMode) -> Unit,
    onCinema: () -> Unit = {},
    showCinema: Boolean = false,
    onToggleImmersive: () -> Unit = {},
    onStats: (String, StatsScope) -> Unit,
    showStats: Boolean = true,
    childrenEmpty: Boolean,
    /** 폰(2026-11-18·24): 시네마·통계·전체 화면은 `⋯`. 보기·번개만 밖에. */
    compact: Boolean = false,
) {
    // 궤도(다이어리 한 쪽 포함)는 구슬·테이프 옆 번개 배지로 옮김(2026-11-30). 표·타임라인·달력·장소는 구슬이 없어 도구 줄에 그대로.
    if (inst != null && query == null && mode != PathMode.Orbit) {
        BoltButton("같은 기록 바로 추가", onClick = onBolt)
    }
    if (GraphFeatures.skinShop) ShopButton(onShop)
    ViewModeButton(mode, onView, showMap = showMap, showTable = showTable)
    if (compact) {
        PathMoreMenu(
            immersive = immersive,
            onToggleImmersive = onToggleImmersive,
            cinema = showCinema,
            onCinema = onCinema,
            stats = showStats && inst != null && query == null,
            onStats = { inst?.let { onStats(it.id, if (childrenEmpty) StatsScope.Same else StatsScope.Children) } },
            skin = if (GraphFeatures.skins) skin.id else null,
            onSkin = onSkin,
        )
        return
    }
    if (showCinema) IconButton(GraphIcons.Play, "시네마", onClick = onCinema)
    if (showStats && inst != null && query == null) {
        IconButton(GraphIcons.Chart, "통계") {
            onStats(inst.id, if (childrenEmpty) StatsScope.Same else StatsScope.Children)
        }
    }
    PathMoreMenu(
        immersive = immersive,
        onToggleImmersive = onToggleImmersive,
        skin = if (GraphFeatures.skins) skin.id else null,
        onSkin = onSkin,
    )
}

/** `⋯` 메뉴: 전체 화면(+ 시네마·통계는 좁은 줄, 2026-11-24). */
@Composable
internal fun PathMoreMenu(
    immersive: Boolean,
    onToggleImmersive: () -> Unit,
    cinema: Boolean = false,
    onCinema: () -> Unit = {},
    stats: Boolean = false,
    onStats: () -> Unit = {},
    /** 있으면 `스킨 설정`(2026-11-30): 누르면 미리보기가 있는 고르기 창. */
    skin: com.arch.sns.core.domain.graph.UiSkinId? = null,
    onSkin: (com.arch.sns.core.domain.graph.UiSkinId) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var more by remember { mutableStateOf(false) }
    var skinOpen by remember { mutableStateOf(false) }
    if (skinOpen && skin != null) SkinPickerDialog(skin, onSkin) { skinOpen = false }
    Box(modifier) {
        IconButton(GraphIcons.More, "더 보기") { more = true }
        // 보기 고르기와 같은 알약 펼치기(2026-11-24). 오른쪽 끝은 ⋮ 버튼 칸 오른쪽 끝에 맞춤(2026-11-30, 예전엔 점에 맞춰 16dp 안쪽).
        PillFan(
            open = more,
            onDismiss = { more = false },
            endInset = 0.dp,
            compact = true,
            // 기호만(2026-12-01): 글자 없이.
            iconOnly = true,
            items = buildList {
                add(FanItem(if (immersive) "상단 바 보이기" else "전체 화면", if (immersive) GraphIcons.Shrink else GraphIcons.Fit, on = false, onClick = onToggleImmersive))
                if (cinema) add(FanItem("시네마", GraphIcons.Play, on = false, onClick = onCinema))
                if (stats) add(FanItem("통계", GraphIcons.Chart, on = false, onClick = onStats))
                if (skin != null) add(FanItem("스킨 설정", GraphIcons.Palette, on = false, onClick = { skinOpen = true }))
            },
        )
    }
}
