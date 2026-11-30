package com.arch.sns.feature.graph

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.arch.sns.core.domain.graph.GraphRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.min

/**
 * 연결 화면(앱의 첫 화면, 명세 "연결과 흐름"). 상단 바는 앱이 [topBar]로 넣는다(+ 블록 만들기, 워드마크, 피드).
 */
@Composable
fun GraphRoute(
    repository: GraphRepository,
    author: String,
    /** 새 블록 만들기 화면 열기. 하위 블록 추가면 부모 id. */
    onNewBlock: (parentId: String?) -> Unit,
    /** 입력줄·빠른 기록 추가(2026-11-15·30): [sameAs]면 같은 기록 추가, [title]이면 타이틀을 적어 둔 새 기록. */
    onNewRecord: (sameAs: String?, title: String?) -> Unit = { _, _ -> onNewBlock(null) },
    /** 표 추가 줄(2026-11-17): 상위·타이틀·분류를 채운 새 하위 기록. */
    onNewChild: (parentId: String, title: String?, keyword: String?) -> Unit = { p, _, _ -> onNewBlock(p) },
    /** 타임라인 날짜 옆 +(2026-11-17): 상위와 언제를 정해 둔 새 기록. */
    onNewAt: (parentId: String?, at: Long) -> Unit = { p, _ -> onNewBlock(p) },
    /** 새 블록 화면에서 발행하고 돌아왔을 때 그 블록을 원자 보기로 연다. */
    focusRequest: String? = null,
    onFocusConsumed: () -> Unit = {},
    topBar: @Composable (onNewBlock: () -> Unit) -> Unit,
    placeSearch: com.arch.sns.core.domain.composer.PlaceSearch = com.arch.sns.core.domain.composer.NoPlaceSearch,
    /** + 메뉴의 [CSV로 추가](2026-11-13). */
    onImportCsv: () -> Unit = {},
    /** CSV 가져오기를 마치고 돌아왔을 때 이 기록의 묶음 탭을 연다. */
    groupRequest: String? = null,
    onGroupConsumed: () -> Unit = {},
) {
    val vm = viewModel<GraphViewModel>(factory = viewModelFactory { initializer { GraphViewModel(repository) } })
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(focusRequest) {
        // 새 기록 화면에서 발행하고 돌아오면: 길 찾기는 보던 자리 그대로(2026-11-17), 전체 지도면 그 기록을 연다.
        focusRequest?.let { if (vm.state.value.mapOpen) vm.open(it); onFocusConsumed() }
    }
    // 가져온 기록이 목록에 들어오면 그 묶음 탭으로(들어오기 전이면 기다린다).
    LaunchedEffect(groupRequest, state.graph) {
        groupRequest?.let { if (vm.selectGroupOf(it)) onGroupConsumed() }
    }
    var addMenu by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    // 전체 화면 여부를 이 기기에 기억(2026-11-17): 앱을 껐다 켜도 마지막 상태로. 원자 보기의 전체 화면은 따로(늘 켜진 채 시작).
    var fullRestored by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("graph_view", android.content.Context.MODE_PRIVATE)
        vm.restoreImmersive(prefs.getBoolean("full", false))
        fullRestored = true
    }
    LaunchedEffect(state.universeImmersive, fullRestored) {
        if (fullRestored) context.getSharedPreferences("graph_view", android.content.Context.MODE_PRIVATE).edit().putBoolean("full", state.universeImmersive).apply()
    }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var exportText by remember { mutableStateOf("") }
    val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri != null) scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val ok = runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(exportText.toByteArray(Charsets.UTF_8)) } != null }.getOrDefault(false)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { vm.showToast(if (ok) "CSV로 저장했어요" else "저장하지 못했어요") }
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalGraphPlaceSearch provides placeSearch) {
    // 편집·상세·자료형 관리 전체 페이지: 앱 상단 바 숨기고 카메라 홀·상태바 뒤를 종이색으로(2026-11-17·23).
    val lightPage = when {
        state.edit?.full == true -> Paper.bg
        state.sheetPage -> Paper.white
        state.fields != null && state.fieldsPage -> Paper.bg
        else -> null
    }
    // 앱 상단 바: 위로 쓸면 숨김, 위에서 내리면 다시 보임(2026-11-20). 표 전체보기로 가린 때는 잠깐 엿보기.
    val tableHidesBar = state.focus == null && state.pathTable && state.pathTableFull && !state.mapOpen
    var topPeek by remember { mutableStateOf(false) }
    var menuHint by remember { mutableStateOf(false) }
    LaunchedEffect(state.immersive) {
        if (!state.immersive) {
            topPeek = false
            menuHint = false
            return@LaunchedEffect
        }
        val prefs = context.getSharedPreferences("graph_view", android.content.Context.MODE_PRIVATE)
        val shown = prefs.getInt("immersive_menu_hint", 0)
        if (shown >= 2) return@LaunchedEffect
        menuHint = true
        delay(2600)
        menuHint = false
        prefs.edit().putInt("immersive_menu_hint", shown + 1).apply()
    }
    Column(Modifier.fillMaxSize().background(lightPage ?: GraphColors.canvas)) {
        // 밝은 페이지는 상태바 패딩 없이 LightPageHost가 홀까지 칠한다.
        when {
            lightPage != null -> Unit
            !state.immersive || topPeek -> Box {
                Column(
                    Modifier.pointerInput(state.immersive) {
                        var dy = 0f
                        detectVerticalDragGestures(
                            onDragStart = { dy = 0f },
                            onDragEnd = {
                                // 위로 쓸기: 엿보기면 다시 숨김, 아니면 상단 바 숨김(전체 화면).
                                if (dy < -40f) {
                                    if (state.immersive) topPeek = false
                                    else vm.setImmersive(true)
                                }
                            },
                        ) { change, d ->
                            dy += d
                            if (d < 0) change.consume()
                        }
                    },
                ) {
                    topBar { addMenu = true }
                }
                // + 메뉴(2026-11-16 다시): 상단 바 + 아래에 흰 카드. 새 기록, CSV로 가져오기.
                if (addMenu) Box(Modifier.align(Alignment.BottomStart).padding(start = 10.dp)) {
                    androidx.compose.ui.window.Popup(
                        alignment = Alignment.TopStart,
                        offset = androidx.compose.ui.unit.IntOffset(0, with(LocalDensity.current) { 6.dp.roundToPx() }),
                        onDismissRequest = { addMenu = false },
                        properties = androidx.compose.ui.window.PopupProperties(focusable = true),
                    ) {
                        Column(
                            Modifier.width(236.dp)
                                .shadow(16.dp, RoundedCornerShape(16.dp))
                                .clip(RoundedCornerShape(16.dp)).background(Paper.white)
                                .padding(6.dp),
                        ) {
                            AddMenuRow(GraphIcons.Plus, "새 기록", "분류와 타이틀부터 적어요", strong = true) { addMenu = false; onNewBlock(null) }
                            if (state.clipboard != null) {
                                val under = state.pathInstBlock
                                val pasteOk = under == null || state.canAddUnder(under)
                                if (pasteOk) {
                                    AddMenuRow(
                                        GraphIcons.Paste,
                                        "붙여넣기",
                                        if (under != null) "‘${under.title}’ 아래에 넣어요" else "복사한 기록을 맨 위에 넣어요",
                                    ) {
                                        addMenu = false
                                        vm.pasteRecord(under?.id)
                                    }
                                }
                            }
                            AddMenuRow(GraphIcons.Upload, "CSV로 가져오기", "여러 기록을 한 번에 넣어요") { addMenu = false; onImportCsv() }
                        }
                    }
                }
            }
            else -> Unit
        }
        Box(Modifier.weight(1f)) {
            GraphScreen(
                state, vm, author, onNewBlock, onNewRecord = onNewRecord, onNewChild = onNewChild, onNewAt = onNewAt,
                // 내보내기(2026-11-17): 길 찾기 꾹 메뉴 내려받기.
                onExport = { blocks, name ->
                    exportText = com.arch.sns.core.domain.graph.CsvExport.of(blocks)
                    exportLauncher.launch("${name.replace(Regex("[\\\\/:*?\"<>|]"), "_")}.csv")
                },
                modifier = Modifier.fillMaxSize().then(
                    when {
                        lightPage != null -> Modifier
                        // 상단 바가 잠깐 열린 동안은 바가 상태바를 먹는다.
                        state.immersive && topPeek -> Modifier
                        state.immersive -> Modifier.statusBarsPadding()
                        else -> Modifier
                    },
                ),
            )
            if (state.immersive && !topPeek && lightPage == null) {
                ImmersiveTopEdge(
                    onReveal = {
                        menuHint = false
                        // 표 전체보기가 바를 가리는 동안은 엿보기(손짓 universe도 같이 끔). 아니면 바로 되돌림.
                        if (tableHidesBar) {
                            if (state.universeImmersive) vm.setImmersive(false)
                            topPeek = true
                        } else {
                            vm.setImmersive(false)
                        }
                    },
                    hint = menuHint,
                )
            }
        }
    }
    }
}

/**
 * 상단 바가 숨겨진 때 위 가장자리에서 내려 보이기(2026-11-19·20).
 * 상시 「메뉴」칸 없이 투명 영역만 두고, 처음 두 번만 짧은 안내를 띄운다.
 */
@Composable
private fun BoxScope.ImmersiveTopEdge(onReveal: () -> Unit, hint: Boolean) {
    val density = LocalDensity.current
    Box(Modifier.fillMaxWidth().align(Alignment.TopCenter)) {
        Box(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(28.dp)
                .pointerInput(Unit) {
                    var dy = 0f
                    detectVerticalDragGestures(
                        onDragStart = { dy = 0f },
                        onDragEnd = {
                            if (dy > with(density) { 16.dp.toPx() }) onReveal()
                        },
                    ) { change, d ->
                        dy += d
                        if (d > 0) change.consume()
                    }
                }
                .semantics { contentDescription = "위에서 내리면 메뉴" },
        )
        if (hint) {
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .statusBarsPadding()
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Glass.copy(alpha = 0.22f))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "위에서 내리면 메뉴",
                    color = GraphColors.label.copy(alpha = 0.9f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GraphScreen(
    state: GraphUiState,
    vm: GraphViewModel,
    author: String,
    onNewBlock: (String?) -> Unit,
    modifier: Modifier = Modifier,
    onNewRecord: (String?, String?) -> Unit = { _, _ -> onNewBlock(null) },
    onNewChild: (parentId: String, title: String?, keyword: String?) -> Unit = { p, _, _ -> onNewBlock(p) },
    /** 타임라인 날짜 옆 +(2026-11-17): 상위와 언제를 정해 둔 새 기록. */
    onNewAt: (parentId: String?, at: Long) -> Unit = { p, _ -> onNewBlock(p) },
    onExport: (List<com.arch.sns.core.domain.graph.GraphBlock>, String) -> Unit = { _, _ -> },
) {
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    val context = LocalContext.current
    val density = LocalDensity.current.density
    // 기기 설정 "애니메이션 줄이기"면 돌지 않고 흐르는 점도 그리지 않는다.
    val motion = remember {
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f) > 0f
    }
    val camera = remember { Camera() }
    val simT = remember { mutableFloatStateOf(0f) }
    val flowT = remember { mutableFloatStateOf(0f) }
    val atomT = remember { mutableFloatStateOf(0f) }
    var size by remember { mutableStateOf(0f to 0f) }
    var fitted by remember { mutableStateOf(false) }
    // 상단 바 숨김·지도 열기 뒤 캔버스 크기가 바뀌면 전체를 맞춘다.
    var fitPending by remember { mutableStateOf(false) }
    LaunchedEffect(state.immersive, state.mapOpen, state.focus) {
        if (state.immersive && state.mapOpen && state.focus == null) fitPending = true
    }
    var counts by remember { mutableStateOf(Triple(0, 0, 0)) }
    var cardH by remember { mutableIntStateOf(0) }
    // 원자 꾹 메뉴·공유(2026-11-18).
    var atomMenu by remember { mutableStateOf(false) }
    var atomShare by remember { mutableStateOf(false) }
    var atomHub by remember { mutableStateOf(false) }
    // 아래 입력줄이 펼쳐졌는가(2026-11-15): 펼친 동안 보기 버튼과 표시줄을 숨긴다.
    var typing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(state)

    // 시간: 전체 화면 회전은 원자 보기·찾기·가까이 확대·회전 멈춤이면 멈춘다.
    // 회전 중지(2026-11-14)면 선 위를 흐르는 점까지 모두 멈춘다(점이 움직여 회전이 안 멈춘 것처럼 보였다).
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L && motion) {
                    val dt = ((now - last) / 1e9f).coerceAtMost(0.05f)
                    val s = current
                    // 가까이 확대해도 멈추지 않고 반 속도로(2026-11-16, 궤도 배치에서 손자를 보려고 확대하므로).
                    val paused = !s.rotating || s.focus != null
                    if (!paused) simT.floatValue += if (levelOf(s.shown, camera) == Level.Close) dt * 0.5f else dt
                    if (s.rotating) flowT.floatValue += dt
                    if (s.focus != null && s.rotating && s.edit == null) atomT.floatValue += dt
                }
                last = now
            }
        }
    }

    fun fitAll() {
        val (w, h) = size
        if (w <= 0f) return
        val b = state.shown.bounds()
        camera.x = (b[0] + b[2]) / 2
        camera.y = (b[1] + b[3]) / 2
        camera.s = min(w / (b[2] - b[0]), h / (b[3] - b[1])) * 0.92f
    }

    /** 축소 한계: 전체 맞춤 배율의 절반(0.02보다 작아질 때만). 블록이 아주 많아도 끝까지 축소된다. */
    LaunchedEffect(state.shown, size) {
        val (w, h) = size
        if (w > 0f) {
            val b = state.shown.bounds()
            val full = min(w / (b[2] - b[0]), h / (b[3] - b[1])) * 0.92f
            camera.minS = min(0.02f, full * 0.5f)
        }
    }

    // 탭을 바꾸면(2026-11-11) 그 묶음을 화면에 맞춘다.
    var lastTab by remember { mutableStateOf<String?>("^init") }
    LaunchedEffect(state.tab, size) {
        if (lastTab != "^init" && lastTab != state.tab && size.first > 0f) fitAll()
        if (size.first > 0f) lastTab = state.tab
    }

    LaunchedEffect(size, fitPending) {
        if (fitPending && size.first > 0f) { fitAll(); fitPending = false }
    }

    fun fitFirst() {
        val (w, h) = size
        val g = state.shown.galaxies.firstOrNull() ?: return
        camera.x = g.x
        camera.y = g.y
        camera.s = min(w, h) * 0.46f / g.radius
    }

    // 처음 열 때: 가장 최근에 고친 블록의 은하.
    LaunchedEffect(state.loading, size) {
        if (!fitted && !state.loading && size.first > 0f && state.graph.blocks.isNotEmpty()) {
            val recent = state.graph.blocks.maxByOrNull { it.updatedAt }
            val gi = recent?.let { state.shown.blocks[it.id]?.galaxy } ?: 0
            val g = state.shown.galaxies.getOrNull(gi)
            if (g != null) {
                camera.x = g.x; camera.y = g.y; camera.s = min(size.first, size.second) * 0.46f / g.radius
            } else fitFirst()
            fitted = true
        }
    }

    // 기록을 지우면(2026-11-10) 배치가 새로 계산돼 은하 자리가 바뀐다. 카메라가 빈 곳을 보지 않게 전체를 맞춰 보인다.
    var lastCount by remember { mutableIntStateOf(-1) }
    LaunchedEffect(state.shown) {
        val n = state.shown.blocks.size
        if (fitted && lastCount >= 0 && n in 1 until lastCount && size.first > 0f) fitAll()
        lastCount = n
    }

    // 위치 보기: 그 블록을 가운데, 화면에 블록이 20개 안팎 보이게(0.4초).
    LaunchedEffect(state.locate) {
        val id = state.locate ?: return@LaunchedEffect
        val (w, h) = size
        val p = state.shown.position(id, simT.floatValue)
        if (p != null && w > 0f) {
            // 손자는 가까이 확대해야 보이므로(2026-11-16) 그 기록이 손자 이하면 적어도 가까이 단계까지.
            val deep = state.shown.blocks[state.graph.repOf(id)]?.let { it.parent != null && (it.depth >= 2 || it.dust) } == true
            val target = scaleFor(state.shown, id, simT.floatValue, w, h).let { if (deep) maxOf(it, 21f / state.shown.shellGap) else it }
            val ax = Animatable(camera.x); val ay = Animatable(camera.y); val asc = Animatable(camera.s)
            launch { ax.animateTo(p.first, tween(400)) { camera.x = value } }
            launch { ay.animateTo(p.second, tween(400)) { camera.y = value } }
            asc.animateTo(target, tween(400)) { camera.s = value }
        }
        vm.located()
    }

    // 원자 길 찾기(2026-11-16): 원자 보기는 편집할 때와 전체 지도에서만. 그 밖에 열리면 길 찾기의 그 기록으로.
    LaunchedEffect(state.focus, state.edit, state.mapOpen) { vm.focusToPath() }
    // 처음 화면에서 지도를 열면 전체를 맞춰 보인다(기록에서 열면 그 자리로 가서 확대, openMap의 locate).
    LaunchedEffect(state.mapOpen) { if (state.mapOpen && state.locate == null) fitPending = true }
    // 가운데 기록이 지워졌으면 처음 화면으로.
    LaunchedEffect(state.graph, state.pathCur) {
        val cur = state.pathCur
        if (cur != null && !state.loading && state.graph.byId[cur] == null) vm.pathHome()
    }
    // 안드로이드 뒤로 가기: 직전 상태(보기·지도·경로·표 전체)로. 없으면 앱이 처리(2026-11-19).
    BackHandler(
        enabled = state.edit == null && state.sheet == null && state.stats == null && state.fields == null &&
            (state.pathCinema || state.navStack.isNotEmpty() || state.mapOpen || state.pathCur != null || state.pathQuery != null || state.pathTableFull),
    ) { vm.pathBack() }

    LaunchedEffect(state.toast) {
        if (state.toast != null) { delay(1800); vm.toastShown() }
    }

    // 화면 크기 Spec을 한 번만 계산해 길 찾기·지도·통계가 공유(2026-11-17).
    // 두 손가락 왼쪽 → 오른쪽 = 이전, 오른쪽 → 왼쪽 = 다음(2026-11-19·20).
    val canPathBack = state.pathCinema || state.navStack.isNotEmpty() || state.mapOpen || state.pathCur != null || state.pathQuery != null || state.pathTableFull
    val canPathForward = state.navForward.isNotEmpty()
    // 링크 이동으로 쌓인 상세: 스택 꼭대기에 다른 경로의 상세가 있으면 시트만 닫지 않고 한 단계 되돌림(2026-11-20).
    val linkSheetBack = state.sheet != null && state.navStack.lastOrNull()?.let { top ->
        top.sheet != null && (top.pathCur != state.pathCur || top.pathInst != state.pathInst || top.sheet != state.sheet)
    } == true
    val twoBack: () -> Unit = {
        when {
            state.pathCinema -> vm.closeCinema()
            state.fields != null -> vm.closeFields()
            linkSheetBack && canPathBack -> vm.pathBack()
            state.sheet != null -> vm.closeSheet()
            canPathBack -> vm.pathBack()
        }
    }
    val twoForward: () -> Unit = {
        // 자료형만 막음. 상세가 열린 채 링크 앞으로 가기는 허용(시트를 프레임이 바꿈).
        if (state.fields == null) vm.pathForward()
    }
    BoxWithConstraints(
        modifier.fillMaxSize().onSizeChanged { size = it.width.toFloat() to it.height.toFloat() }
            .twoFingerBack(
                enabled = state.edit == null && (state.fields != null || state.sheet != null || canPathBack || canPathForward),
                onBack = twoBack,
                onForward = twoForward,
            ),
    ) {
        ProvidePathSpec(maxWidth.value, maxHeight.value) {
        // 상세에서 연 전체 페이지 편집(2026-11-30)은 원자 보기를 띄우지 않는다: 보던 보기(타임라인 등)가 뒤에 남는다.
        val atom = atomOf(state).takeUnless { state.edit?.openedAsFull == true && !state.mapOpen }
        val pathSpec = LocalPathSpec.current ?: pathSpecOrCompute(maxWidth, maxHeight)
        val sheetBlock = state.sheet?.let { state.graph.byId[it] }
        // 태블릿 두 칸: 길 찾기 | 상세(2026-11-17). 지도·원자 보기·편집 중에는 쓰지 않는다.
        val dualDetail = pathSpec.dualPane && sheetBlock != null && !state.mapOpen && atom == null &&
            state.edit == null && !state.loading && state.graph.blocks.isNotEmpty()
        BackHandler(enabled = dualDetail) {
            if (linkSheetBack && canPathBack) vm.pathBack() else vm.closeSheet()
        }
        when {
            atom != null -> {
                LaunchedEffect(atom.core.id) { atomMenu = false; atomShare = false }
                val records = state.graph.sameRecords(atom.core).takeIf { state.edit == null }.orEmpty()
                AtomView(
                    atom = atom,
                    atomT = atomT,
                    flowT = flowT,
                    motion = motion,
                    hideOthers = state.hideOthers,
                    editing = state.edit != null,
                    activeRow = state.edit?.active,
                    topPad = cardH + 24 * density,
                    bottomPad = (if (state.edit != null) size.second * 0.5f else if (records.isNotEmpty()) 150 * density else 36 * density),
                    onTap = { t ->
                        when (t) {
                            AtomTap.Core -> vm.openSheet(atom.core.id, page = true)
                            AtomTap.CoreLong -> atomMenu = true
                            is AtomTap.Block -> vm.open(t.id)
                            is AtomTap.Row -> vm.focusRow(t.index)
                            is AtomTap.RowLong -> {
                                if (state.canEdit(atom.core)) vm.startEdit(row = t.index, part = "value")
                                else vm.showToast("편집 권한이 없습니다.")
                            }
                            is AtomTap.RowDelete -> vm.removeRow(t.index)
                            is AtomTap.MapLink -> runCatching { uriHandler.openUri(t.url) }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                AtomCard(
                    block = atom.core,
                    path = state.graph.ancestors(atom.core).take(2).reversed(),
                    // 공유 묶음의 남의 기록이면 쓴 사람(2026-11-13).
                    author = state.writerOf(atom.core)?.let { "@$it" } ?: author,
                    canBack = state.history.isNotEmpty(),
                    editing = state.edit != null,
                    onBack = vm::back,
                    onLocate = { vm.locate(atom.core.id) },
                    onDelete = null,
                    onClose = vm::closeFocus,
                    onOpen = vm::open,
                    onSheet = { vm.openSheet(atom.core.id, page = true) },
                    onLongPress = { atomMenu = true },
                    modifier = Modifier.padding(12.dp).fillMaxWidth().onSizeChanged { cardH = it.height },
                    onKeywordColor = { vm.setKeywordColor(atom.core.keyword, it) },
                )
                if (atomMenu && state.edit == null) {
                    androidx.compose.foundation.layout.Box(
                        Modifier
                            .fillMaxSize()
                            .clickable { atomMenu = false }
                            .semantics { contentDescription = "메뉴 닫기" },
                    )
                    // 핵 오른쪽에 붙임(2026-11-18). 화면 왼쪽 끝·오른쪽 위 도구와 떨어뜨림.
                    androidx.compose.foundation.layout.Column(
                        Modifier
                            .align(Alignment.Center)
                            .offset(x = 56.dp)
                            .semantics { contentDescription = "기록 메뉴" },
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AtomMenuDot(GraphIcons.Copy, "복사", Glass.copy(alpha = 0.16f), GraphColors.label) {
                            atomMenu = false
                            vm.copyRecord(atom.core.id)
                        }
                        if (state.clipboard != null && state.canAddUnder(atom.core)) {
                            AtomMenuDot(GraphIcons.Paste, "붙여넣기", Glass.copy(alpha = 0.16f), GraphColors.label) {
                                atomMenu = false
                                vm.pasteRecord(atom.core.id)
                            }
                        }
                        // 꾹 메뉴 정리(2026-11-30): SNS 이미지·내려받기는 `공유` 시트로.
                        AtomMenuDot(GraphIcons.ShareOut, "공유", Glass.copy(alpha = 0.16f), GraphColors.label) {
                            atomMenu = false
                            atomHub = true
                        }
                        if (state.canEdit(atom.core)) {
                            AtomMenuDot(GraphIcons.Trash, "삭제", StatusColors.dangerOnDark, Color.White) {
                                atomMenu = false
                                vm.askDelete(atom.core.id)
                            }
                        }
                    }
                }
                if (atomHub) {
                    ShareHubSheet(
                        atom.core,
                        onDismiss = { atomHub = false },
                        onPublic = if (atom.core.mine) ({ on, ch -> vm.setPublicLink(atom.core.id, on, ch) }) else null,
                        onImage = if (atom.core.mine) ({ atomShare = true }) else null,
                        onExport = {
                            onExport(
                                com.arch.sns.core.domain.graph.RecordPath.subtree(state.graph, atom.core, allInstances = true).reversed(),
                                atom.core.title,
                            )
                        },
                    )
                }
                if (atomShare) {
                    RecordShareDialog(
                        state.graph,
                        atom.core,
                        if (atom.core.mine) author else null,
                    ) { atomShare = false }
                }
                if (records.isNotEmpty()) {
                    // 시간 줄(2026-11-15): 개수 줄을 숨기고 하단바 바로 위로 내린다.
                    RecordLine(records, atom.core.id, vm::open, onStats = { vm.openStats(atom.core.id, com.arch.sns.core.domain.graph.StatsScope.Same) }, modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(start = 12.dp, end = 8.dp, bottom = 12.dp), onEditTime = vm::askTime)
                } else {
                    val (_, down, links) = atomCounts(state.graph, atom.core)
                    // 다른 블록을 숨기면 캔버스 글 대신 개수 줄 끝에 "숨김"(2026-11-10).
                    // 상위는 하나뿐이라 세지 않는다(2026-11-15). 하위와 링크만.
                    Hud("하위 $down · 링크 $links" + if (state.hideOthers && atom.outers.isNotEmpty()) " · 숨김" else "", Modifier.align(Alignment.BottomStart))
                }
            }
            state.loading -> Unit
            state.graph.blocks.isEmpty() -> EmptyState({ onNewBlock(null) }, Modifier.align(Alignment.Center))
            // 원자 길 찾기(2026-11-16): 연결 화면의 첫 화면. 예전 우주 보기는 전체 지도로.
            // 태블릿이면 상세를 오른쪽 칸에 둔다(2026-11-17, dualPane).
            !state.mapOpen -> {
                val pathActions = PathActions(
                    setPublicLink = vm::setPublicLink,
                    go = vm::go,
                    pathHome = vm::pathHome,
                    jump = vm::jump,
                    pathBack = { vm.pathBack() },
                    pathSearch = vm::pathSearch,
                    pathSearchEverywhere = vm::pathSearchEverywhere,
                    openSheet = { id, page -> vm.openSheet(id, page) },
                    pickInstance = vm::pickInstance,
                    pickTableAll = vm::pickTableAll,
                    askTime = vm::askTime,
                    open = vm::open,
                    startEdit = vm::startEdit,
                    askDelete = vm::askDelete,
                    setPlanStatus = { id, st -> vm.setPlanStatus(id, st) },
                    moveChild = vm::moveChild,
                    nestUnder = vm::nestUnder,
                    openStats = vm::openStats,
                    openMap = vm::openMap,
                    toggleImmersive = vm::toggleImmersive,
                    openShare = vm::openShare,
                    toggleOmni = vm::toggleOmni,
                    setOmniHidden = vm::setOmniHidden,
                    toggleTable = vm::togglePathTable,
                    setView = vm::setPathView,
                    setViewSilent = { vm.setPathView(it, record = false) },
                    setSkin = { vm.setUiSkin(it) },
                    openShop = { vm.openShop(true) },
                    setTableFull = vm::setPathTableFull,
                    setTimelineNewestFirst = vm::setTimelineNewestFirst,
                    openTimelineAt = { d -> vm.openTimelineAt(d.toEpochDay()) },
                    clearTimelineFocus = vm::clearTimelineFocus,
                    openCinema = vm::openCinema,
                    quickAdd = vm::quickAdd,
                    saveCell = vm::saveCell,
                    saveDraft = vm::saveDraft,
                    moveTime = { id, at -> vm.moveTime(id, at) },
                    renameTitle = vm::renameTitle,
                    showToast = vm::showToast,
                    openFields = vm::openFields,
                    menuOpen = vm::menuOpen,
                    copyRecord = vm::copyRecord,
                    pasteRecord = vm::pasteRecord,
                    pasteRecordAt = { p, at -> vm.pasteRecordAt(p, at) },
                )
                if (dualDetail && sheetBlock != null) {
                    Row(Modifier.fillMaxSize()) {
                        PathView(
                            state = state,
                            actions = pathActions,
                            author = author,
                            onNewBlock = onNewBlock,
                            onNewRecord = onNewRecord,
                            onNewChild = onNewChild,
                            onNewAt = onNewAt,
                            onExport = onExport,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        // 오른쪽 칸: 상태바 뒤까지 흰 바탕(카메라 홀, 2026-11-17).
                        Box(Modifier.weight(1f).fillMaxHeight().background(Paper.white)) {
                            Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                                GraphRecordDetail(
                                    state = state,
                                    block = sheetBlock,
                                    author = author,
                                    uriHandler = uriHandler,
                                    vm = vm,
                                    onClose = vm::closeSheet,
                                    embedFullEdit = true,
                                )
                            }
                        }
                    }
                } else {
                    PathView(
                        state = state,
                        actions = pathActions,
                        author = author,
                        onNewBlock = onNewBlock,
                        onNewRecord = onNewRecord,
                        onNewChild = onNewChild,
                        onNewAt = onNewAt,
                        onExport = onExport,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            // 전체 지도(2026-11-16): 예전 우주 보기. 위 묶음 탭으로 최상위 부모마다 가른다.
            else -> {
                Universe(
                    graph = state.shown.graph,
                    layout = state.shown,
                    camera = camera,
                    simT = simT,
                    flowT = flowT,
                    motion = motion,
                    // 길 찾기에서 보던 기록을 밝힌다.
                    highlightId = state.pathInstBlock?.id,
                    // 점을 누르면 길 찾기로 들어가고, 바로 엿보기(절반)로 내용을 보여 준다(2026-11-19).
                    // (검색 locate는 지도를 닫지 않음 — MapSearch.)
                    onTap = { id ->
                        if (id != null) {
                            vm.go(id)
                            vm.openSheet(id, page = false)
                        }
                    },
                    onCounts = { s, g, l -> counts = Triple(s, g, l) },
                    names = state.shown.graph.galaxies.mapNotNull { g -> g.core?.let { c -> state.groupNames[c.id]?.let { g.index to it } } }.toMap(),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        // 전체 지도: 묶음 탭 + 보기(지도) 같은 줄, 아래 검색(2026-11-16·24).
        if (state.mapOpen && atom == null && state.edit == null && !state.loading && state.graph.blocks.isNotEmpty()) {
            val chromePad = pathSpec.chromePad.dp
            Row(
                Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    // 오른쪽 끝: `⋮` 점이 화면 끝에서 왼쪽 묶음 드롭(시작 12dp)과 같은 거리가 되게(2026-11-24). 아래 offset과 짝.
                    .padding(top = if (state.immersive) 12.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MapTabs(
                    tabs = state.tabs,
                    selected = state.tab,
                    onSelect = vm::selectTab,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.weight(1f))
                ViewModeButton(
                    mode = PathMode.Atlas,
                    onPick = vm::setPathView,
                    showMap = true,
                    showTable = true,
                )
                Spacer(Modifier.width(4.dp))
                ViewButton(
                    if (state.rotating) GraphIcons.Pause else GraphIcons.Play,
                    if (state.rotating) "회전 중지" else "회전 시작",
                    !state.rotating,
                    vm::toggleRotate,
                    showDot = false,
                )
                Spacer(Modifier.width(4.dp))
                PathMoreMenu(
                    immersive = state.immersive,
                    onToggleImmersive = vm::toggleImmersive,
                    // 36dp 칸 안 점(폭 약 3.5dp)이 가운데라 칸 오른쪽에서 점까지 약 16dp. 4dp 내밀어 점 오른쪽 = 화면 끝 12dp.
                    modifier = Modifier.offset(x = 4.dp),
                )
            }
            MapSearch(
                graph = state.graph,
                onLocate = { id ->
                    // 지도를 연 채로 그 점으로 확대(닫지 않음).
                    if (!state.mapOpen) vm.openMap()
                    vm.locate(id)
                },
                // 화면 아래 가운데(2026-11-19): 엄지가 닿는 자리. 키보드가 올라오면 함께 올라간다.
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding()
                    // 좌우 12dp(길 찾기 찾기와 같음, 2026-11-24).
                    .padding(start = 12.dp, end = 12.dp, bottom = 16.dp),
                atBottom = true,
            )
        }
        GraphBoxOverlays(
            state = state,
            vm = vm,
            atom = atom,
            typing = typing,
            cardH = cardH,
            context = context,
        )
        GraphHostSheets(
            state = state,
            vm = vm,
            author = author,
            uriHandler = uriHandler,
            sheetSideBySide = dualDetail,
        )
        } // ProvidePathSpec
    }
}

