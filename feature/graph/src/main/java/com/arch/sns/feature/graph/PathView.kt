package com.arch.sns.feature.graph

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.PathSizing
import com.arch.sns.core.domain.graph.RecordPath
import kotlin.math.sin

/*
 * 원자 길 찾기(2026-11-16, 명세 "원자 길 찾기"). 연결 화면의 첫 화면. 한 계층씩 들어간다.
 * 배치·여백은 PathSizing.Spec / Vert. 조각: PathChrome · PathCenter · PathBody · PathSearchStrip.
 */

internal val Glass get() = com.arch.sns.core.designsystem.ArchColors.starlight
internal val Ink get() = Paper.ink

/** PathView가 GraphViewModel 타입에 묶이지 않도록 넘기는 동작. */
internal data class PathActions(
    val go: (String) -> Unit,
    val pathHome: () -> Unit,
    /** crumbs 상위: 트리 점프(지금을 스택에 안 쌓음, 2026-11-19). */
    val jump: (String) -> Unit = {},
    /** 이전 화면으로(2026-11-17): navStack 복원. */
    val pathBack: () -> Unit,
    val pathSearch: (String) -> Unit,
    val pathSearchEverywhere: () -> Unit,
    /** 상세. [page] true=전체, false=절반 엿보기(타임라인·장소). */
    val openSheet: (String, Boolean) -> Unit,
    val pickInstance: (String) -> Unit,
    val askTime: (String) -> Unit,
    val open: (String) -> Unit,
    val startEdit: () -> Unit,
    val askDelete: (String) -> Unit,
    val setPlanStatus: (String, com.arch.sns.core.domain.graph.PlanStatus) -> Unit,
    val moveChild: (String, List<RecordPath.Group>, Int, Int) -> Unit,
    val openStats: (String, com.arch.sns.core.domain.graph.StatsScope) -> Unit,
    val openMap: () -> Unit,
    val openShare: (String) -> Unit,
    val toggleOmni: () -> Unit,
    val setOmniHidden: (Boolean) -> Unit,
    /** 하위 줄을 궤도와 표 사이에서 바꾼다(2026-11-17). */
    val toggleTable: () -> Unit,
    /** 보기 드롭박스(2026-11-18). */
    val setView: (PathMode) -> Unit = {},
    /** 쓸 수 없는 보기 강제 해제(스택에 안 쌓음, 2026-11-19). */
    val setViewSilent: (PathMode) -> Unit = {},
    /** 표 한 장 전체보기(머리 오른쪽 버튼, 2026-11-18). */
    val setTableFull: (Boolean) -> Unit = {},
    /** 표의 추가 줄: (상위 id, 분류, 타이틀, 적은 항목)으로 바로 만든다. 화면은 그대로(2026-11-17). */
    val quickAdd: (String?, String, String, List<Map<String, Any?>>) -> String?,
    /** 표 새 줄을 칸마다 보낼 때 이미 만든 기록 고치기(2026-11-17). */
    val saveDraft: (String, String, List<Map<String, Any?>>) -> Unit,
    /** 표에서 타이틀 바꾸기(2026-11-17): (기록 id, 새 타이틀, 같은 기록 모두). */
    val renameTitle: (String, String, Boolean) -> Unit,
    /** 타임라인에서 끌어 옮긴 언제(2026-11-17). */
    val moveTime: (String, Long) -> Unit,
    /** 표에서 칸을 고쳐 저장(2026-11-17). */
    val saveCell: (String, List<Map<String, Any?>>) -> Unit,
    val showToast: (String) -> Unit,
    /** 꾹 메뉴 설정: 자료형 추가 시트(2026-11-18). */
    val openFields: (String) -> Unit = {},
)

@Composable
internal fun PathView(
    state: GraphUiState,
    actions: PathActions,
    author: String,
    onNewBlock: (String?) -> Unit,
    onNewRecord: (String?, String?) -> Unit,
    onNewKeyword: (String) -> Unit,
    onFull: () -> Unit,
    modifier: Modifier = Modifier,
    onExport: (List<GraphBlock>, String) -> Unit = { _, _ -> },
    onNewChild: (parentId: String, title: String?, keyword: String?) -> Unit = { p, _, _ -> onNewBlock(p) },
    onNewAt: (parentId: String?, at: Long) -> Unit = { p, _ -> onNewBlock(p) },
) {
    val graph = state.graph
    val inst = state.pathInstBlock
    val query = state.pathQuery
    val group = remember(graph, inst?.id) { inst?.let { RecordPath.groupOf(graph, it) } }
    // 타임라인은 가장 최근 회차만 기준으로 하위·찾기를 본다(2026-11-18). 궤도·표는 고른 회차.
    val timelineOn = state.pathTimeline
    val scopeInst = if (timelineOn) group?.latest ?: inst else inst
    val orderKey = if (query != null) null else scopeInst?.id ?: RecordPath.ROOT_ORDER
    val order = orderKey?.let { state.childOrders[it] }.orEmpty()
    val items = remember(graph, scopeInst?.id, query, order, state.pathSearchEverywhere, timelineOn) {
        when {
            query != null -> RecordPath.search(
                graph,
                query,
                within = scopeInst.takeUnless { state.pathSearchEverywhere },
                allInstances = !timelineOn,
            )
            scopeInst != null -> RecordPath.children(graph, scopeInst, order)
            else -> RecordPath.roots(graph, order)
        }
    }
    val slots = remember(items) { RecordPath.slots(items) }
    val home = inst == null && query == null
    // 장소 보기: 통계처럼 모든 회차·손자까지(처음 화면은 전체). 직속 줄·고른 회차만 보지 않음(2026-11-18).
    val placeGroups = remember(graph, inst?.id, query) {
        when {
            query != null -> items
            else -> com.arch.sns.core.domain.graph.PlaceAreas.scopeGroups(graph, inst)
        }
    }
    val showMap = remember(placeGroups) { placeGroups.any { com.arch.sns.core.domain.graph.PlaceAreas.spotOf(it) != null } }
    // 표: 비교·채울 항목 열이 있을 때만(타이틀만인 하위 리스트는 숨김, 2026-11-18).
    val showTable = remember(items, group?.id, query) {
        if (query != null) com.arch.sns.core.domain.graph.RecordTable.worthOpening(items)
        else com.arch.sns.core.domain.graph.RecordTable.worthOpening(items, group)
    }

    val rootFocus = androidx.compose.ui.platform.LocalFocusManager.current
    BoxWithConstraints(
        modifier.fillMaxSize().background(Brush.verticalGradient(listOf(com.arch.sns.core.designsystem.ArchColors.skyEdge, com.arch.sns.core.designsystem.ArchColors.skyGlow)))
            .pointerInput(Unit) { detectTapGestures { rootFocus.clearFocus() } },
    ) {
        val w = maxWidth
        // GraphScreen이 넣은 Spec을 쓰고, 없으면 이 칸 크기로 계산(2026-11-17).
        val spec = pathSpecOrCompute(w, maxHeight)
        val short = spec.short
        val h = spec.layoutHeight.dp
        val tableOn = state.pathTable || timelineOn || state.pathMap
        // short 들어가면 검색 숨김, 풀리면 표/타임라인이 아닐 때만 다시 연다(2026-11-17).
        // wasShort는 첫 진입을 잡으려고 false에서 시작.
        var wasShort by remember { mutableStateOf(false) }
        LaunchedEffect(short, tableOn) {
            val next = spec.omniHiddenForShortChange(wasShort, short, tableOn)
            wasShort = short
            if (next != null) actions.setOmniHidden(next)
        }
        // 장소·표가 이 줄에서 쓸 수 없으면 궤도로(2026-11-18). 강제 전환은 스택에 안 쌓음(2026-11-19).
        LaunchedEffect(showMap, state.pathMap) {
            if (state.pathMap && !showMap) actions.setViewSilent(PathMode.Orbit)
        }
        LaunchedEffect(showTable, state.pathTable) {
            if (state.pathTable && !showTable) actions.setViewSilent(PathMode.Orbit)
        }
        // 타임라인으로 들어오면 최근 회차로 맞춤(crumbs·통계와 목록 기준이 같게).
        LaunchedEffect(timelineOn, group?.latest?.id) {
            val latest = group?.latest ?: return@LaunchedEffect
            if (timelineOn && inst != null && inst.id != latest.id) actions.pickInstance(latest.id)
        }
        val pageScroll = rememberScrollState()
        val mode = PathMode.of(state)
        val omniHidden = state.omniHidden

        StarField(Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().then(if (short) Modifier.verticalScroll(pageScroll) else Modifier)) {
            Box(Modifier.fillMaxWidth().height(h)) {
                val atomY = spec.atomY().dp
                val hasLine = group != null && group.instances.size > 1 && query == null
                val wide = spec.wide
                val sideLine = hasLine && wide
                val belowLine = hasLine && !sideLine
                val midTop = spec.midTop(sideLine).dp
                val bandTop = spec.bandTop(atomY.value, belowLine).dp
                val bandTopY = if (wide) midTop else bandTop
                // 항목·링크 없을 때·처음 화면·찾기: 바닥값. 기록 화면은 PathOrbitStack이 측정(2026-11-17).
                val floorItemY = spec.itemY(
                    home = home,
                    hasQuery = query != null,
                    wide = wide,
                    belowLine = belowLine,
                    atomY = atomY.value,
                ).dp
                val orbitClear = spec.orbitClearance().dp

                if (home) {
                    PathHomeChrome(
                        state = state,
                        author = author,
                        graph = graph,
                        spec = spec,
                        tableOn = tableOn,
                        mode = mode,
                        showMap = showMap,
                        showTable = showTable,
                        onFull = onFull,
                        actions = actions,
                    )
                } else {
                    PathNavChrome(
                        graph = graph,
                        inst = inst,
                        query = query,
                        group = group,
                        spec = spec,
                        tableOn = tableOn,
                        pathTable = state.pathTable,
                        pathTableFull = state.pathTableFull,
                        mode = mode,
                        showMap = showMap,
                        showTable = showTable,
                        immersive = state.immersive,
                        onFull = onFull,
                        onNewRecord = onNewRecord,
                        actions = actions,
                    )
                }

                if (inst != null && query == null && !tableOn) {
                    PathCenterHead(
                        graph = graph,
                        inst = inst,
                        group = group,
                        spec = spec,
                        sideLine = sideLine,
                        belowLine = belowLine,
                        atomY = atomY,
                        actions = actions,
                        author = author,
                        canEdit = state.canEdit(inst),
                        onExport = onExport,
                    )
                }
                if (query != null) {
                    PathQueryHead(
                        query = query,
                        inst = inst,
                        itemsEmpty = items.isEmpty(),
                        searchEverywhere = state.pathSearchEverywhere,
                        layoutHeight = h,
                        onSearchEverywhere = actions.pathSearchEverywhere,
                    )
                }

                val add = {
                    when {
                        query != null -> onNewRecord(null, query.trim())
                        inst != null -> onNewBlock(inst.id)
                        else -> onNewBlock(null)
                    }
                }
                if (tableOn && (items.isNotEmpty() || inst != null || (state.pathMap && showMap))) {
                    PathTableOrTimeline(
                        items = items,
                        placeGroups = placeGroups,
                        group = group,
                        graph = graph,
                        inst = inst,
                        query = query,
                        home = home,
                        timelineOn = timelineOn,
                        omniHidden = omniHidden,
                        spec = spec,
                        state = state,
                        actions = actions,
                        onAdd = add,
                        onNewAt = onNewAt,
                    )
                } else if (inst != null && query == null) {
                    // 기록 화면: 띠 높이 재고 궤도를 한 패스에(SubcomposeLayout, 2026-11-17).
                    PathOrbitStack(
                        contentTop = bandTopY,
                        floorItemY = floorItemY,
                        clearance = orbitClear,
                        band = {
                            PathFieldsNotesBand(
                                graph = graph,
                                inst = inst,
                                spec = spec,
                                actions = actions,
                                canEdit = state.canEdit(inst),
                            )
                        },
                        orbit = { itemY ->
                            PathOrbitBody(
                                slots = slots,
                                items = items,
                                graph = graph,
                                inst = inst,
                                query = query,
                                orderKey = orderKey,
                                width = w,
                                itemY = itemY,
                                spec = spec,
                                state = state,
                                actions = actions,
                                onAdd = add,
                                onNewRecord = onNewRecord,
                                onExport = onExport,
                            )
                        },
                    )
                } else {
                    PathOrbitBody(
                        slots = slots,
                        items = items,
                        graph = graph,
                        inst = inst,
                        query = query,
                        orderKey = orderKey,
                        width = w,
                        itemY = floorItemY,
                        spec = spec,
                        state = state,
                        actions = actions,
                        onAdd = add,
                        onNewRecord = onNewRecord,
                        onExport = onExport,
                    )
                }
                if (!omniHidden && tableOn) {
                    Box(
                        Modifier
                            .zIndex(2f)
                            .fillMaxSize()
                            .padding(
                                top = PathSizing.Vert.OMNI_DISMISS_TOP.dp,
                                bottom = PathSizing.Vert.OMNI_DISMISS_BOTTOM.dp,
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { rootFocus.clearFocus(); actions.setOmniHidden(true) },
                    )
                }
            }
        }
        PathSearchStrip(
            graph = graph,
            items = items,
            query = query,
            home = home,
            tableOn = tableOn,
            omniHidden = omniHidden,
            spec = spec,
            actions = actions,
            onNewKeyword = onNewKeyword,
            onNewRecord = onNewRecord,
        )
    }
}

/** 배경의 옅은 별(늘 같은 자리). */
@Composable
internal fun StarField(modifier: Modifier) {
    val stars = remember {
        val r = java.util.Random(7)
        List(70) { Triple(r.nextFloat(), r.nextFloat(), r.nextFloat()) }
    }
    val t = twinkle()
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        for ((i, s) in stars.withIndex()) {
            val (fx, fy, a) = s
            val phase = (t + i * 0.07f) % 1f
            val blink = 0.55f + 0.45f * ((sin(phase * Math.PI.toFloat() * 2f).toFloat() + 1f) / 2f)
            drawCircle(
                color = Color.White.copy(alpha = (0.10f + a * 0.30f) * blink),
                radius = 1.2f + a * 1.6f,
                center = Offset(fx * w, fy * h),
            )
        }
    }
}

/** 0~1을 천천히 도는 시간(약 3.2초). 기기 설정 "애니메이션 줄이기"면 0에 멈춘다. */
@Composable
internal fun twinkle(): Float {
    val context = LocalContext.current
    val motion = remember {
        runCatching {
            android.provider.Settings.Global.getFloat(
                context.contentResolver,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        }.getOrDefault(1f) > 0f
    }
    if (!motion) return 0f
    val tr = rememberInfiniteTransition(label = "twinkle")
    val v by tr.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3200, easing = LinearEasing)),
        label = "twinkle",
    )
    return v
}
