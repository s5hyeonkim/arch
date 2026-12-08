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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.arch.sns.core.domain.graph.RecordTimeline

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
    if (state.pathStats && inst == null) {
        // 처음 화면 통계(12-08): 분류 칩을 골라 모아 보는 분류 통계를 궤도 자리에.
        KindStatsPane(
            graph, null,
            prefs = state.statsPrefs, onHide = actions.hideStatLine, onShow = actions.showStatLine,
            pageMax = spec.pageMax.dp, inDialog = false,
            modifier = Modifier.align(Alignment.TopCenter).zIndex(1f)
                .padding(start = chromePad, end = chromePad, top = tableTop + topExtra, bottom = tableBottom)
                .navigationBarsPadding()
                .fillMaxWidth()
                .fillMaxHeight(),
        )
    } else if (state.pathStats && inst != null) {
        // 통계 보기(12-08): 예전 통계 창의 몸통을 궤도 자리에. 하위가 있으면 `하위 기록` 탭부터.
        val kids = remember(graph, inst.id) { com.arch.sns.core.domain.graph.stats.PathStats.descendants(graph, inst).isNotEmpty() }
        PathStatsTabs(
            graph, inst, kids,
            prefs = state.statsPrefs, onHide = actions.hideStatLine, onShow = actions.showStatLine,
            wide = spec.wide, pageMax = spec.pageMax.dp, inDialog = false,
            modifier = Modifier.align(Alignment.TopCenter).zIndex(1f)
                .padding(start = chromePad, end = chromePad, top = tableTop + topExtra, bottom = tableBottom)
                .navigationBarsPadding()
                .fillMaxWidth()
                .fillMaxHeight(),
        )
    } else if (state.pathMap) {
        // 장소 보기(2026-11-18): 모든 회차·손자 장소. 줄 누르면 상세.
        PathPlaceMap(
            groups = placeGroups,
            // 처음 화면은 `모든 기록` 머리 없음(2026-11-23). 기록 안·찾기만.
            head = if (home && query == null) null
            else ({ n -> viewHead(home, query, group?.latest ?: inst, "아래 장소 기록 ${n}개", "장소 기록 ${n}개") }),
            onItem = { actions.openSheet(it.latest.id, false) },
            modifier = Modifier.align(Alignment.TopCenter).zIndex(1f)
                .padding(start = chromePad, end = chromePad, top = tableTop + topExtra, bottom = tableBottom)
                .navigationBarsPadding()
                .fillMaxWidth()
                .fillMaxHeight(),
        )
    } else if (state.pathCalendar) {
        // 달력(2026-11-24): 타임라인과 같이 **잎만**(직속도 날짜가 어긋날 수 있음).
        val within = (group?.latest ?: inst)?.takeIf { query == null }
        val calGroups = remember(graph.blocks, items, query, within?.id) {
            val slots = if (query != null) RecordTimeline.searchLeafSlots(graph, items)
            else RecordTimeline.leafSlots(graph, within)
            slots.map { it.show }
        }
        val calHead = if (home) null
        else viewHead(home, query, group?.latest ?: inst, "아래 기록 ${calGroups.size}개", "기록 ${calGroups.size}개")
        val focusDay = within?.let {
            java.time.Instant.ofEpochMilli(it.createdAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        }
        PathCalendar(
            groups = calGroups,
            // 처음 화면은 `모든 기록`과 개수를 두지 않는다(2026-11-23).
            head = calHead,
            onItem = { actions.openSheet(it.latest.id, false) },
            onMove = actions.moveTime,
            onAddAt = { at -> onNewAt(within?.id, at) },
            onSetStatus = actions.setPlanStatus,
            canEdit = state::canEdit,
            onOpenTimeline = actions.openTimelineAt,
            focusDay = focusDay,
            // 두 칸(달력 + 그날 목록)은 가로로 넓은 태블릿만.
            wide = spec.isTablet && !spec.tall,
            modifier = Modifier.align(Alignment.TopCenter).zIndex(1f)
                .padding(start = chromePad, end = chromePad, bottom = tableBottom, top = tableTop + topExtra)
                .navigationBarsPadding()
                .fillMaxWidth()
                .fillMaxHeight(),
        )
    } else if (timelineOn) {
        // 잎만 · 같은 기록 회차도 각각(2026-11-23). 범위는 지금 기록 아래(모든 회차·손자).
        val within = (group?.latest ?: inst)?.takeIf { query == null }
        val timelineSlots = remember(graph.blocks, items, query, within?.id) {
            if (query != null) RecordTimeline.searchLeafSlots(graph, items)
            else RecordTimeline.leafSlots(graph, within)
        }
        PathTimelineList(
            slots = timelineSlots,
            graph = graph,
            within = within,
            newestFirst = state.pathTimelineNewestFirst,
            onNewestFirst = actions.setTimelineNewestFirst,
            // 처음 화면은 `모든 기록` 머리 없음(2026-11-23). 기록 안·찾기만.
            head = if (home && query == null) null
            else viewHead(home, query, group?.latest ?: inst, "아래 기록 ${timelineSlots.size}개", "기록 ${timelineSlots.size}개"),
            // 타임라인: 목록이 본편 → 절반 엿보기. 잎은 하위 없어 `›` 없음.
            onItem = { actions.openSheet(it.latest.id, false) },
            onEnter = { actions.go(it.latest.id) },
            hasChildren = { g -> !graph.children[g.latest.id].isNullOrEmpty() },
            onTime = actions.askTime,
            onMove = actions.moveTime,
            onSetStatus = actions.setPlanStatus,
            // 새 기록 상위도 최근 회차(목록과 같게).
            onAddAt = { at -> onNewAt((group?.latest ?: inst)?.takeIf { query == null }?.id, at) },
            // 날짜 옆 +로 붙여넣기(2026-11-30): 복사한 기록이 있고 여기 아래에 둘 수 있을 때.
            onPasteAt = run {
                val under = (group?.latest ?: inst)?.takeIf { query == null }
                if (state.clipboard != null && (under == null || state.canAddUnder(under))) ({ at: Long -> actions.pasteRecordAt(under?.id, at) }) else null
            },
            canEdit = state::canEdit,
            // 건 링크는 대상의 가장 최근 회차로(2026-11-18, 상세 보기와 같게).
            onLink = { actions.go(graph.repOf(it)) },
            onAdd = onAdd,
            scrollToDay = state.timelineFocusDay?.let { java.time.LocalDate.ofEpochDay(it) },
            onScrollToDayDone = actions.clearTimelineFocus,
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
            key = "${inst?.id}|$query|${state.pathTableAll}",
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
            // 회차 전체일 때 새 줄 상위는 최근 회차(2026-11-20).
            onAddRow = { kw, title, fields ->
                val parentId = when {
                    query != null -> null
                    state.pathTableAll && group != null -> group.latest.id
                    else -> inst?.id
                }
                actions.quickAdd(parentId, kw, title, fields)
            },
            onAddColumn = { editId, _ ->
                val b = state.graph.byId[editId]
                when {
                    b == null -> Unit
                    !state.canEdit(b) -> actions.showToast("편집 권한이 없어요")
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
    /** 궤도 가운데 아래 한계(2026-11-19): 넘으면 띠와의 여유를 [minClearance]까지 줄여 검색줄과 겹치지 않게. */
    maxItemY: Dp = Dp.Infinity,
    minClearance: Dp = clearance,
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
            val full = with(density) { (topPx + bandH + clearPx).toDp() }
            val tight = with(density) { (topPx + bandH + minClearance.roundToPx()).toDp() }
            // 아래 한계를 넘으면 여유를 줄인다. 그래도 넘으면(띠가 아주 김) 띠와 겹치지 않는 자리까지만.
            if (full <= maxItemY) full else maxOf(maxItemY, tight)
        } else {
            minOf(floorItemY, maxItemY)
        }
        val orbitPlaceables = subcompose(itemY) {
            orbit(itemY)
        }.map { it.measure(constraints) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            orbitPlaceables.forEach { it.placeRelative(0, 0) }
            // 띠를 궤도 위에(2026-11-22): 궤도 칸(가운데 위 120dp까지 넓힌 손짓 칸)이 띠 아래쪽을 덮어
            // 링크 쪽지·항목 칩을 눌러도 궤도가 먼저 받아 아무 일 없었다. 빈 자리는 그대로 궤도로 내려간다.
            bandPlaceables.forEach { it.placeRelative(0, topPx, zIndex = 1f) }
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
    /** SNS 이미지 카드 크레딧(내 기록일 때, 2026-11-30). */
    author: String = "",
) {
    // 정렬(12-07): 모두 함께 보이고 순서만(직접 정렬·분류별·이름별·최근 변경). 고르는 곳은 도구 줄 정렬 기호.
    val inside = inst != null && query == null
    val context = androidx.compose.ui.platform.LocalContext.current
    remember { OrbitSortPref.load(context); 0 }
    val sort = if (inside) OrbitSortPref.mode else com.arch.sns.core.domain.graph.OrbitSort.Manual
    val rev = inside && OrbitSortPref.reverse
    val keep = remember(items, sort, rev) { sort.order(items, rev) }
    val manual = sort == com.arch.sns.core.domain.graph.OrbitSort.Manual && !rev
    val shownItems = remember(items, keep) { keep.map { items[it] } }
    val shownSlots = if (manual) slots else RecordPath.slots(shownItems)
    Orbit(
        slots = shownSlots,
        key = "${inst?.id}|$query|${sort.name}|$rev",
        width = width,
        radius = spec.radius.dp,
        step = spec.step,
        reach = spec.reach,
        itemY = itemY,
        large = spec.wide,
        addLabel = when { query != null -> "새 기록"; inst != null -> "하위 기록"; else -> "새 기록" },
        // 찾기: 탭=절반 상세(뒤 찾기 유지). 들어가기는 꾹 메뉴(2026-11-23).
        onItem = if (query != null) {
            { g -> actions.openSheet(g.faceForSearch(query, graph).id, false) }
        } else {
            { g -> actions.go(g.latest.id) }
        },
        onEnter = if (query != null) ({ g -> actions.go(g.faceForSearch(query, graph).id) }) else null,
        onAdd = onAdd,
        onAddSame = { g -> onNewRecord(g.latest.id, null) },
        onDelete = { g -> actions.askDelete(g.latest.id) },
        onEdit = { g ->
            val b = g.latest
            if (!state.canEdit(b)) actions.showToast("편집 권한이 없어요")
            else { actions.open(b.id); actions.startEdit() }
        },
        onExport = { g -> onExport(RecordPath.subtree(graph, g.latest, allInstances = true).reversed(), g.latest.title) },
        onInvite = { g ->
            val b = g.latest
            val head = graph.ancestors(b).lastOrNull() ?: b
            actions.openShare(b.shareId ?: head.shareId ?: head.id)
        },
        onCopy = { g -> actions.copyRecord(g.latest.id) },
        onPaste = if (state.clipboard == null) null else { g ->
            if (!state.canAddUnder(g.latest)) actions.showToast("하위를 추가할 수 없어요")
            else actions.pasteRecord(g.latest.id)
        },
        onSetStatus = { g, st -> actions.setPlanStatus(g.latest.id, st) },
        onSettings = { g -> actions.openFields(g.latest.id) },
        onMenuOpen = actions.menuOpen,
        canEdit = state::canEdit,
        // 끌어 옮기기(12-07): 정렬 중이면 보이는 순서에서 옮긴 결과를 내 순서로 저장하고 정렬을 끈다.
        onMove = if (orderKey == null) null else ({ from, to ->
            actions.moveChild(orderKey, shownItems, from, to)
            if (!manual) OrbitSortPref.clear(context)
        }),
        onNest = if (orderKey == null) null else ({ from, into ->
            val child = shownItems.getOrNull(from)
            val under = shownItems.getOrNull(into)
            when {
                child == null || under == null -> Unit
                !state.canEdit(child.latest) -> actions.showToast("편집 권한이 없어요")
                else -> actions.nestUnder(child, under)
            }
        }),
        fieldHintQuery = query,
        pathHint = if (query != null) {
            { g -> graph.parentOf(g.faceForSearch(query, graph))?.title }
        } else null,
        graph = graph,
        shareCredit = { g -> if (g.latest.mine) author else null },
        onPublic = { g, on, ch -> actions.setPublicLink(g.latest.id, on, ch) },
    )
}

/**
 * 타임라인·장소·달력 머리(2026-11-19).
 * 기록 안이면 그 기록, 찾는 중은 `'말' 찾은 기록`.
 * 처음 화면은 호출측에서 `null`(2026-11-23, `모든 기록` 문구 없음).
 */
internal fun viewHead(home: Boolean, query: String?, at: GraphBlock?, inSub: String, allSub: String): ViewHead = when {
    query != null -> ViewHead(null, "'$query' 찾은 기록", allSub)
    home || at == null -> ViewHead(null, "기록", allSub) // 폴백(호출측이 home이면 보통 null)
    else -> ViewHead(at, at.title, inSub)
}
