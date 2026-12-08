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
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.arch.sns.core.designsystem.ArchSkin
import com.arch.sns.core.designsystem.LocalArchSkin
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.PathSizing
import com.arch.sns.core.domain.graph.RecordPath
import kotlin.math.sin

/*
 * 원자 길 찾기(2026-11-16, 명세 "원자 길 찾기"). 연결 화면의 첫 화면. 한 계층씩 들어간다.
 * 배치·여백은 PathSizing.Spec / Vert. 조각: PathChrome · PathCenter · PathBody · PathSearchStrip.
 */

internal val Glass get() = PathPaint.current.glass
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
    /** 표 회차 「전체」(2026-11-20). */
    val pickTableAll: () -> Unit = {},
    val askTime: (String) -> Unit,
    val open: (String) -> Unit,
    val startEdit: () -> Unit,
    val askDelete: (String) -> Unit,
    val setPlanStatus: (String, com.arch.sns.core.domain.graph.PlanStatus) -> Unit,
    val moveChild: (String, List<RecordPath.Group>, Int, Int) -> Unit,
    /** 궤도: 다른 원자 위에 놓아 하위로 넣기(2026-11-23). */
    val nestUnder: (RecordPath.Group, RecordPath.Group) -> Unit = { _, _ -> },
    val openStats: (String, com.arch.sns.core.domain.graph.StatsScope) -> Unit,
    val openMap: () -> Unit,
    /** 앱 상단 바 숨김/보이기(`⋯` 전체 화면, 2026-11-24). */
    val toggleImmersive: () -> Unit = {},
    val openShare: (String) -> Unit,
    /** 링크로 공개 켜기·끄기(기록 id, 켬, 하위 포함, 2026-12-01). */
    val setPublicLink: (String, Boolean, Boolean) -> Unit = { _, _, _ -> },
    val toggleOmni: () -> Unit,
    val setOmniHidden: (Boolean) -> Unit,
    /** 하위 줄을 궤도와 표 사이에서 바꾼다(2026-11-17). */
    val toggleTable: () -> Unit,
    /** 보기 드롭박스(2026-11-18). */
    val setView: (PathMode) -> Unit = {},
    /** 쓸 수 없는 보기 강제 해제(스택에 안 쌓음, 2026-11-19). */
    val setViewSilent: (PathMode) -> Unit = {},
    /** 스킨(2026-11-23). */
    val setSkin: (com.arch.sns.core.domain.graph.UiSkinId) -> Unit = {},
    /** 꾸미기 샵 열기(2026-11-23). */
    val openShop: () -> Unit = {},
    /** 표 한 장 전체보기(머리 오른쪽 버튼, 2026-11-18). */
    val setTableFull: (Boolean) -> Unit = {},
    /** 타임라인 정렬: 최근이 위(2026-11-23). */
    val setTimelineNewestFirst: (Boolean) -> Unit = {},
    /** 달력 → 타임라인, 그 날로 스크롤(2026-11-23). */
    val openTimelineAt: (java.time.LocalDate) -> Unit = {},
    val clearTimelineFocus: () -> Unit = {},
    /** 시네마(캠코더 사진 테이프, 2026-11-23). */
    val openCinema: () -> Unit = {},
    /** 토너먼트(2026-12-04). 잎이 16개 이상일 때만 버튼이 있다. */
    val openTournament: () -> Unit = {},
    /** 통계 보기의 항목 숨기기·보이기(12-08). */
    val hideStatLine: (String, String) -> Unit = { _, _ -> },
    val showStatLine: (String, String) -> Unit = { _, _ -> },
    /** 처음 화면 통계 = 분류 통계(2026-12-08). */
    val openKindStats: () -> Unit = {},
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
    /** 꾹 메뉴가 열림·닫힘(2026-11-19): 검색창 잠시 숨기기. */
    val menuOpen: (Boolean) -> Unit = {},
    /** 기록 복사(2026-11-24). */
    val copyRecord: (String) -> Unit = {},
    /** 복사한 기록을 [parentId] 아래에 붙이기(null=맨 위). */
    val pasteRecord: (String?) -> Unit = {},
    /** 그 때로 붙여넣기(2026-11-30, 타임라인 날짜 옆 +). */
    val pasteRecordAt: (String?, Long) -> Unit = { p, _ -> pasteRecord(p) },
)

@Composable
internal fun PathView(
    state: GraphUiState,
    actions: PathActions,
    author: String,
    onNewBlock: (String?) -> Unit,
    onNewRecord: (String?, String?) -> Unit,
    modifier: Modifier = Modifier,
    onExport: (List<GraphBlock>, String) -> Unit = { _, _ -> },
    onNewChild: (parentId: String, title: String?, keyword: String?) -> Unit = { p, _, _ -> onNewBlock(p) },
    onNewAt: (parentId: String?, at: Long) -> Unit = { p, _ -> onNewBlock(p) },
) {
    val graph = state.graph
    val inst = state.pathInstBlock
    val query = state.pathQuery
    val group = remember(graph, inst?.id) { inst?.let { RecordPath.groupOf(graph, it) } }
    // 타임라인·달력: 범위 기준은 최근 회차(crumbs와 맞춤), 잎은 모든 회차·손자(2026-11-24).
    // 궤도·표는 고른 회차. 표 회차 「전체」는 모든 회차 직속 하위(2026-11-20).
    val timelineOn = state.pathTimeline || state.pathCalendar
    val tableAll = state.pathTable && state.pathTableAll && group != null && query == null
    val scopeInst = if (timelineOn) group?.latest ?: inst else inst
    val orderKey = when {
        query != null -> null
        tableAll -> group.latest.id
        else -> scopeInst?.id ?: RecordPath.ROOT_ORDER
    }
    val order = orderKey?.let { state.childOrders[it] }.orEmpty()
    // graph.blocks(구조 동등)로 키: 지우기·칸 고침 뒤 목록이 바로 다시 계산되게(2026-11-24).
    val items = remember(
        graph.blocks, scopeInst?.id, query, order, state.pathSearchEverywhere, timelineOn, tableAll, group?.key,
    ) {
        when {
            query != null -> RecordPath.search(
                graph,
                query,
                within = scopeInst.takeUnless { state.pathSearchEverywhere },
                // 타임라인·달력은 회차마다 잎으로 펼치므로 모든 회차를 찾는다(2026-11-23).
                allInstances = true,
            )
            tableAll -> RecordPath.childrenAll(graph, group, order)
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
    // 스킨·샵 숨김 중에는 기본만(저장값은 두고 화면만, 2026-11-23).
    val shop = if (GraphFeatures.skinShop) state.uiShop else com.arch.sns.core.domain.graph.UiShop()
    val skinId = if (GraphFeatures.skins) state.uiSkin.id else com.arch.sns.core.domain.graph.UiSkinId.Default
    val skinTokens = remember(skinId, shop.handFontId, shop.titleFontId, shop.stampPackId, shop.stickerPackId) {
        ArchSkin.ofWire(
            skinId.wire,
            com.arch.sns.core.designsystem.ArchSkinDecor(
                handFontId = shop.handFontId,
                titleFontId = shop.titleFontId,
                stampPackId = shop.stampPackId,
                stickerPackId = shop.stickerPackId,
            ),
        )
    }
    // 바탕(2026-11-30): 다이어리는 종이(라이트 크림, 다크 어두운 종이), 기본은 밤하늘.
    val palette = when {
        !skinTokens.paperBackground -> PathPaint.Sky
        com.arch.sns.core.designsystem.ArchPaper.dark -> PathPaint.PaperDark
        else -> PathPaint.PaperLight
    }
    if (PathPaint.current != palette) PathPaint.current = palette
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { PathPaint.current = PathPaint.Sky } }
    // 크림 종이면 상태바·내비 아이콘을 어둡게(다크 종이는 밝게).
    if (palette.paper) LightPageSystemBars()
    CompositionLocalProvider(LocalArchSkin provides skinTokens) {
    BoxWithConstraints(
        modifier.fillMaxSize().background(Brush.verticalGradient(listOf(palette.bgTop, palette.bgBottom)))
            .pointerInput(Unit) { detectTapGestures { rootFocus.clearFocus() } },
    ) {
        val w = maxWidth
        // GraphScreen이 넣은 Spec을 쓰고, 없으면 이 칸 크기로 계산(2026-11-17).
        val spec = pathSpecOrCompute(w, maxHeight)
        val short = spec.short
        val h = spec.layoutHeight.dp
        val tableOn = state.pathTable || timelineOn || state.pathMap || state.pathStats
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
        // 통계 보기는 기록 안, 볼 만한 통계가 있을 때만(12-08). 찾기·처음 화면이면 궤도로.
        // 처음 화면(기록 없음)은 분류 통계라 기록이 하나라도 있으면 된다.
        val statsOk = query == null && (if (inst == null) graph.blocks.isNotEmpty() else com.arch.sns.core.domain.graph.stats.PathStats.worthOpening(graph, inst))
        LaunchedEffect(statsOk, state.pathStats) {
            if (state.pathStats && !statsOk) actions.setViewSilent(PathMode.Orbit)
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

        if (!palette.paper) StarField(Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().then(if (short) Modifier.verticalScroll(pageScroll) else Modifier)) {
            Box(Modifier.fillMaxWidth().height(h)) {
                val atomY = spec.atomY().dp
                val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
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
                        pathTableAll = state.pathTableAll,
                        mode = mode,
                        showMap = showMap,
                        showTable = showTable,
                        immersive = state.immersive,
                        skin = state.uiSkin,
                        onNewRecord = onNewRecord,
                        actions = actions,
                    )
                }

                // 다이어리 하위 리스트(2026-11-30): 기록 안이면 가운데 기록 + 궤도 대신 줄 공책 한 쪽.
                val page = diaryPage() && inst != null && query == null && !tableOn
                if (inst != null && query == null && !tableOn && !page) {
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
                        canPaste = state.clipboard != null && state.canAddUnder(inst),
                        onExport = onExport,
                        onBolt = { onNewRecord(inst.id, null) },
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
                } else if (page) {
                    PathDiaryPage(
                        graph = graph,
                        inst = inst,
                        items = items,
                        actions = actions,
                        onAdd = add,
                        canAdd = state.canAddUnder(inst),
                        canEdit = state.canEdit(inst),
                        onBolt = { onNewRecord(inst.id, null) },
                        top = spec.tableTop(home = false, hasQuery = false).dp,
                        bottom = spec.tableBottom(omniHidden).dp + navBottom,
                        side = spec.chromePad.dp,
                        modifier = Modifier.zIndex(1f),
                    )
                } else if (inst != null && query == null) {
                    // 기록 화면: 띠 높이 재고 궤도를 한 패스에(SubcomposeLayout, 2026-11-17).
                    PathOrbitStack(
                        contentTop = bandTopY,
                        floorItemY = floorItemY,
                        clearance = orbitClear,
                        // 검색줄·손잡이와 궤도 칸이 겹치지 않게(2026-11-19, 가로 태블릿).
                        maxItemY = h - navBottom - spec.orbitFloorGap(omniHidden).dp,
                        minClearance = PathSizing.Vert.ORBIT_MIN_CLEAR.dp,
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
                                author = author,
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
                        author = author,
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
        // 모든 보기: 검색 숨기면 손잡이로 바로 교체, 위로 쓸면 다시(2026-11-23).
        PathSearchStrip(
            graph = graph,
            items = items,
            query = query,
            home = home,
            tableOn = tableOn,
            omniHidden = omniHidden,
            spec = spec,
            actions = actions,
            onNewRecord = onNewRecord,
        )
    }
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
            val blink = 0.55f + 0.45f * ((sin(phase * Math.PI.toFloat() * 2f) + 1f) / 2f)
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
