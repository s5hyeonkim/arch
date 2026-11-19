package com.arch.sns.feature.graph

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.PathSizing
import com.arch.sns.core.domain.graph.RecordPath

/**
 * 표·타임라인·궤도 본문(2026-11-17). 위·아래 여백은 Spec 헬퍼.
 */
@Composable
internal fun BoxScope.PathTableOrTimeline(
    items: List<RecordPath.Group>,
    /** 장소 보기용(모든 회차·손자). 없으면 [items]. */
    placeGroups: List<RecordPath.Group> = items,
    group: RecordPath.Group?,
    graph: ConnectionGraph,
    inst: GraphBlock?,
    query: String?,
    home: Boolean,
    timelineOn: Boolean,
    omniHidden: Boolean,
    spec: PathSizing.Spec,
    state: GraphUiState,
    actions: PathActions,
    onAdd: () -> Unit,
    onNewAt: (String?, Long) -> Unit,
) {
    // 표 모드 전체 화면만 위 여백을 도구 줄로 줄임(타임라인·장소는 그대로, 2026-11-18).
    val tableTop = spec.tableTop(
        home = home,
        hasQuery = query != null,
        tableImmersive = state.pathTable && state.pathTableFull,
    ).dp
    val tableBottom by animateDpAsState(
        targetValue = spec.tableBottom(omniHidden).dp,
        animationSpec = tween(320, easing = FastOutSlowInEasing),
        label = "tableBottom",
    )
    val chromePad = spec.chromePad.dp
    val topExtra = if (spec.isTablet) PathSizing.Vert.TABLE_TOP_TABLET_EXTRA.dp else 0.dp
    if (state.pathMap) {
        // 장소 보기(2026-11-18): 모든 회차·손자 장소. 줄 누르면 상세.
        PathPlaceMap(
            groups = placeGroups,
            // 머리(2026-11-19): 지금 기록의 장소 보기임을 분명히.
            head = { n -> viewHead(home, query, group?.latest ?: inst, "아래 장소 기록 ${n}개", "장소 기록 ${n}개") },
            onItem = { actions.openSheet(it.latest.id, false) },
            modifier = Modifier.align(Alignment.TopCenter).zIndex(1f)
                .padding(start = chromePad, end = chromePad, top = tableTop + topExtra, bottom = tableBottom)
                .navigationBarsPadding()
                .fillMaxWidth()
                .fillMaxHeight(),
        )
    } else if (timelineOn) {
        PathTimelineList(
            groups = items,
            // 처음 화면은 최근이 위(역순). 그 밖은 오래된 것부터(2026-11-17).
            newestFirst = home,
            // 머리(2026-11-19): 지금 보는 기록(분류 색, @분류, 타이틀)과 `하위 기록 N개`.
            head = viewHead(home, query, group?.latest ?: inst, "하위 기록 ${items.size}개", "기록 ${items.size}개"),
            // 타임라인: 목록이 본편 → 절반 엿보기. `›`로 들어가기(2026-11-18).
            onItem = { actions.openSheet(it.latest.id, false) },
            onEnter = { actions.go(it.latest.id) },
            // 최근 회차 아래에만 하위가 있을 때 `›`(타임라인 기준과 같게, 2026-11-18).
            hasChildren = { g -> !graph.children[g.latest.id].isNullOrEmpty() },
            onTime = actions.askTime,
            onMove = actions.moveTime,
            onSetStatus = actions.setPlanStatus,
            // 새 기록 상위도 최근 회차(목록과 같게).
            onAddAt = { at -> onNewAt((group?.latest ?: inst)?.takeIf { query == null }?.id, at) },
            canEdit = state::canEdit,
            // 건 링크는 대상의 가장 최근 회차로(2026-11-18, 상세 보기와 같게).
            onLink = { actions.go(graph.repOf(it)) },
            onAdd = onAdd,
            modifier = Modifier.align(Alignment.TopCenter).zIndex(1f)
                .padding(start = chromePad, end = chromePad, bottom = tableBottom, top = tableTop + topExtra)
                .navigationBarsPadding()
                .fillMaxWidth()
                .fillMaxHeight(),
        )
    } else {
        PathTable(
            groups = items,
            self = group,
            key = "${inst?.id}|$query",
            addLabel = when { query != null -> "새 기록"; inst != null -> "하위 기록"; else -> "새 기록" },
            chipLimit = spec.tableChipLimit,
            tableFull = state.pathTableFull,
            onTableFull = actions.setTableFull,
            onPinchBack = actions.pathBack,
            onItem = { actions.go(it.latest.id) },
            onLink = { actions.go(graph.repOf(it)) },
            canEdit = state::canEdit,
            onSaveCell = actions.saveCell,
            onSaveDraft = actions.saveDraft,
            onRename = actions.renameTitle,
            onDeleteRow = actions.askDelete,
            linkSearch = { q ->
                val t = q.trim()
                graph.blocks.asSequence()
                    .filter { t.isEmpty() || it.title.contains(t, ignoreCase = true) || it.keyword.contains(t.removePrefix("@"), ignoreCase = true) }
                    .sortedByDescending { maxOf(it.updatedAt, it.createdAt) }
                    .distinctBy { graph.repOf(it.id) }
                    .take(30).toList()
            },
            blockOf = { id -> graph.byId[id] },
            onAdd = onAdd,
            onAddRow = { kw, title, fields -> actions.quickAdd(inst?.takeIf { query == null }?.id, kw, title, fields) },
            onAddColumn = { editId, _ ->
                val b = state.graph.byId[editId]
                when {
                    b == null -> Unit
                    !state.canEdit(b) -> actions.showToast("편집 권한이 없습니다.")
                    else -> { actions.open(editId); actions.startEdit() }
                }
            },
            modifier = Modifier.align(Alignment.TopCenter).zIndex(1f)
                .padding(start = chromePad, end = chromePad, top = tableTop, bottom = tableBottom)
                .navigationBarsPadding()
                .fillMaxWidth()
                .fillMaxHeight(),
        )
    }
}

/**
 * 항목·링크 띠를 한 번 잰 뒤 그 높이로 궤도를 둔다(2026-11-17).
 * onSizeChanged→상태→재구성 루프 없이 SubcomposeLayout 한 패스.
 */
@Composable
internal fun PathOrbitStack(
    contentTop: Dp,
    floorItemY: Dp,
    clearance: Dp,
    band: @Composable () -> Unit,
    orbit: @Composable (itemY: Dp) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    SubcomposeLayout(modifier.fillMaxSize()) { constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val bandPlaceables = subcompose("band") {
            Box(Modifier.fillMaxWidth().wrapContentHeight(), contentAlignment = Alignment.TopCenter) {
                band()
            }
        }.map { it.measure(loose.copy(maxWidth = constraints.maxWidth)) }
        val bandH = bandPlaceables.maxOfOrNull { it.height } ?: 0
        val topPx = with(density) { contentTop.roundToPx() }
        val clearPx = with(density) { clearance.roundToPx() }
        val itemY = if (bandH > 0) {
            with(density) { (topPx + bandH + clearPx).toDp() }
        } else {
            floorItemY
        }
        val orbitPlaceables = subcompose(itemY) {
            orbit(itemY)
        }.map { it.measure(constraints) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            bandPlaceables.forEach { it.placeRelative(0, topPx) }
            orbitPlaceables.forEach { it.placeRelative(0, 0) }
        }
    }
}

@Composable
internal fun PathOrbitBody(
    slots: List<RecordPath.Slot>,
    items: List<RecordPath.Group>,
    graph: ConnectionGraph,
    inst: GraphBlock?,
    query: String?,
    orderKey: String?,
    width: Dp,
    itemY: Dp,
    spec: PathSizing.Spec,
    state: GraphUiState,
    actions: PathActions,
    onAdd: () -> Unit,
    onNewRecord: (String?, String?) -> Unit,
    onExport: (List<GraphBlock>, String) -> Unit,
) {
    Orbit(
        slots = slots,
        key = "${inst?.id}|$query",
        width = width,
        radius = spec.radius.dp,
        step = spec.step,
        reach = spec.reach,
        itemY = itemY,
        large = spec.wide,
        addLabel = when { query != null -> "새 기록"; inst != null -> "하위 기록"; else -> "새 기록" },
        onItem = { actions.go(it.latest.id) },
        onAdd = onAdd,
        onAddSame = { g -> onNewRecord(g.latest.id, null) },
        onDelete = { g -> actions.askDelete(g.latest.id) },
        onEdit = { g ->
            val b = g.latest
            if (!state.canEdit(b)) actions.showToast("편집 권한이 없습니다.")
            else { actions.open(b.id); actions.startEdit() }
        },
        onExport = { g -> onExport(RecordPath.subtree(graph, g.latest, allInstances = true).reversed(), g.latest.title) },
        onInvite = { g ->
            val b = g.latest
            val head = graph.ancestors(b).lastOrNull() ?: b
            actions.openShare(b.shareId ?: head.shareId ?: head.id)
        },
        onSetStatus = { g, st -> actions.setPlanStatus(g.latest.id, st) },
        onSettings = { g -> actions.openFields(g.latest.id) },
        canEdit = state::canEdit,
        onMove = if (orderKey == null) null else ({ from, to -> actions.moveChild(orderKey, items, from, to) }),
    )
}

/** 타임라인·장소 머리(2026-11-19). 기록 안이면 그 기록, 처음 화면은 `모든 기록`, 찾는 중은 `'말' 찾은 기록`. */
internal fun viewHead(home: Boolean, query: String?, at: GraphBlock?, inSub: String, allSub: String): ViewHead = when {
    query != null -> ViewHead(null, "'$query' 찾은 기록", allSub)
    home || at == null -> ViewHead(null, "모든 기록", allSub)
    else -> ViewHead(at, at.title, inSub)
}
