package com.arch.sns.feature.graph

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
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
    /** 입력줄에서 새 기록(2026-11-15): [sameAs]면 그 기록의 같은 기록 추가, [title]이면 타이틀을 적어 둔 새 기록. */
    onNewRecord: (sameAs: String?, title: String?) -> Unit = { _, _ -> onNewBlock(null) },
    /** 길 찾기 첫 화면의 바로 쓰기 칩(2026-11-16): 그 분류를 채운 새 기록. */
    onNewKeyword: (keyword: String) -> Unit = { onNewBlock(null) },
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
        focusRequest?.let { vm.open(it); onFocusConsumed() }
    }
    // 가져온 기록이 목록에 들어오면 그 묶음 탭으로(들어오기 전이면 기다린다).
    LaunchedEffect(groupRequest, state.graph) {
        groupRequest?.let { if (vm.selectGroupOf(it)) onGroupConsumed() }
    }
    var addMenu by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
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
    Column(Modifier.fillMaxSize().background(GraphColors.canvas)) {
        // 전체 화면이면 상단 바를 가리고 캔버스가 상태 표시줄 아래부터 쓴다.
        if (!state.immersive) Box {
            topBar { addMenu = true }
            // + 메뉴(2026-11-16 다시): 상단 바 + 아래에 흰 카드. 새 기록, CSV로 가져오기, CSV로 내보내기(모든 기록).
            // 상단 바 아래 왼쪽 모서리를 기준점으로(상태 표시줄 높이와 상관없이 바로 아래에).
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
                        AddMenuRow(GraphIcons.Upload, "CSV로 가져오기", "여러 기록을 한 번에 넣어요") { addMenu = false; onImportCsv() }
                    }
                }
            }
        }
        GraphScreen(
            state, vm, author, onNewBlock, onNewRecord = onNewRecord, onNewKeyword = onNewKeyword,
            // 내보내기(2026-11-16): 길 찾기 줄의 원자를 꾹 눌러 그 기록과 아래를 CSV로.
            onExport = { blocks, name ->
                exportText = com.arch.sns.core.domain.graph.CsvExport.of(blocks)
                exportLauncher.launch("${name.replace(Regex("[\\\\/:*?\"<>|]"), "_")}.csv")
            },
            modifier = Modifier.weight(1f).then(if (state.immersive) Modifier.statusBarsPadding() else Modifier))
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GraphScreen(state: GraphUiState, vm: GraphViewModel, author: String, onNewBlock: (String?) -> Unit, modifier: Modifier = Modifier, onNewRecord: (String?, String?) -> Unit = { _, _ -> onNewBlock(null) }, onNewKeyword: (String) -> Unit = { onNewBlock(null) }, onExport: (List<com.arch.sns.core.domain.graph.GraphBlock>, String) -> Unit = { _, _ -> }) {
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
    // 전체 화면을 켠 뒤 캔버스 크기가 바뀌면 전체를 맞춘다.
    var fitPending by remember { mutableStateOf(false) }
    var counts by remember { mutableStateOf(Triple(0, 0, 0)) }
    var cardH by remember { mutableIntStateOf(0) }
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
                    val paused = !s.rotating || s.focus != null || s.search != null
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
    // 안드로이드 뒤로 가기: 지도 닫기, 찾기 닫기, 한 단계 위. 처음 화면이면 앱이 처리한다.
    androidx.activity.compose.BackHandler(
        enabled = state.edit == null && state.sheet == null && state.stats == null &&
            (state.mapOpen || state.pathCur != null || state.pathQuery != null),
    ) { vm.pathBack() }

    LaunchedEffect(state.toast) {
        if (state.toast != null) { delay(1800); vm.toastShown() }
    }

    Box(modifier.fillMaxSize().onSizeChanged { size = it.width.toFloat() to it.height.toFloat() }) {
        val atom = atomOf(state)
        when {
            atom != null -> {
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
                            AtomTap.Core -> vm.openSheet(atom.core.id)
                            is AtomTap.Block -> vm.open(t.id)
                            is AtomTap.Row -> vm.focusRow(t.index)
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
                    onDelete = if (state.canEdit(atom.core)) ({ vm.askDelete(atom.core.id) }) else null,
                    onClose = vm::closeFocus,
                    onOpen = vm::open,
                    onSheet = { vm.openSheet(atom.core.id) },
                    modifier = Modifier.padding(12.dp).fillMaxWidth().onSizeChanged { cardH = it.height },
                    onKeywordColor = { vm.setKeywordColor(atom.core.keyword, it) },
                )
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
            !state.mapOpen -> PathView(
                state, vm, author, onNewBlock, onNewRecord, onNewKeyword,
                onFull = vm::toggleImmersive,
                onExport = onExport,
                modifier = Modifier.fillMaxSize(),
            )
            // 전체 지도(2026-11-16): 예전 우주 보기. 탭, 목록 보기, 입력줄은 없다(고르기와 찾기는 길 찾기가 맡는다).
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
                    // 전체 지도에서 점을 누르면 지도를 닫고 길 찾기의 그 기록으로(2026-11-16).
                    onTap = { id -> if (id != null) vm.go(id) },
                    onCounts = { s, g, l -> counts = Triple(s, g, l) },
                    names = state.shown.graph.galaxies.mapNotNull { g -> g.core?.let { c -> state.groupNames[c.id]?.let { g.index to it } } }.toMap(),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        // 받은 공유 초대(2026-11-13): 우주 보기 위쪽 띠(기록이 하나도 없어도 보인다). 여럿이면 하나씩.
        if (atom == null && state.search == null && state.edit == null) {
            state.invites.firstOrNull()?.let { inv ->
                InviteBanner(
                    inv, more = state.invites.size - 1, busy = state.shareBusy,
                    onAccept = { vm.respondInvite(inv.rootId, true) },
                    onDecline = { vm.respondInvite(inv.rootId, false) },
                    modifier = Modifier.align(Alignment.TopCenter).padding(start = 12.dp, end = 12.dp, top = 64.dp).fillMaxWidth(),
                )
            }
        }
        // 보기 버튼(2026-11-15 다시): 배경 없는 작은 아이콘을 가로로, 오른쪽 위. 우주 보기는 기록 모음 버튼과 같은 줄,
        // 원자 보기는 카드 바로 아래 오른쪽. 켜진 것은 하늘색 아이콘 + 아래 작은 점.
        // 길 찾기는 자기 버튼을 쓴다(2026-11-16). 이 줄은 전체 지도와 원자 보기에서만.
        val showControls = !typing && state.edit == null && state.search == null && state.graph.blocks.isNotEmpty() && !state.loading && (state.mapOpen || atom != null)
        if (showControls) {
            val density = LocalDensity.current
            val topPad = if (atom != null) with(density) { cardH.toDp() } + 12.dp + 4.dp else 16.dp
            Row(
                Modifier.align(Alignment.TopEnd).padding(top = topPad, end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                // 전체 지도(2026-11-16): 켜진 지도 버튼을 누르면 길 찾기로 돌아간다. 지도에는 입력줄과 목록 보기가 없다.
                if (atom == null && state.mapOpen) ViewButton(GraphIcons.Map, "길 찾기로", true) { vm.pathBack() }
                if (atom != null || !state.listView) ViewButton(if (state.rotating) GraphIcons.Pause else GraphIcons.Play, if (state.rotating) "회전 중지" else "회전 시작", !state.rotating, vm::toggleRotate)
                if (atom != null) {
                    ViewButton(GraphIcons.Eye, if (state.hideOthers) "연관 기록 켜기" else "연관 기록 끄기", state.hideOthers, vm::toggleHide)
                }
                // 전체 화면(2026-11-10): 켜면 상단 바까지 가리고(우주 보기면 전체를 맞춰 보임), 다시 누르면 상단 바가 돌아온다.
                ViewButton(if (state.immersive) GraphIcons.Shrink else GraphIcons.Fit, if (state.immersive) "전체 화면 끄기" else "전체 화면", state.immersive) {
                    if (!state.immersive && atom == null) fitPending = true
                    vm.toggleImmersive()
                }
            }
        }
        // 예시 기록 안내(2026-11-10): 처음 들어왔을 때 예시 기록 설명을 먼저, "예시 보기"로 예시를 연다.
        // 계정마다 한 번(2026-11-12): 예시 맨 위 기록 id로 기억한다.
        // 관심사 묻기(2026-11-16): 기록이 하나도 없는 새 계정에 한 번. 고르면 그 예시를 넣고, 아래 예시 안내가 뜬다.
        val uid = state.myUid
        var asked by remember(uid) { mutableStateOf(uid.isEmpty() || interestAsked(context, uid)) }
        if (!asked && !state.loading && state.graph.blocks.isEmpty()) {
            InterestPicker(
                busy = state.seeding,
                onPick = { sets -> vm.seedSamples(sets) { markInterestAsked(context, uid); asked = true } },
                onSkip = { markInterestAsked(context, uid); asked = true },
            )
        }
        val root = if (!state.loading) sampleRoot(state.graph, state.sampleFirst) else null
        var introSeen by remember(root?.id) { mutableStateOf(root?.let { sampleIntroSeen(context, it.id) } ?: true) }
        val sample = root?.takeIf { !introSeen && state.focus == null && state.edit == null }
        if (sample != null) {
            SampleIntro(
                sample,
                onShow = { markSampleIntroSeen(context, sample.id); introSeen = true; vm.open(sample.id) },
                onSkip = { markSampleIntroSeen(context, sample.id); introSeen = true },
            )
        }
        state.alert?.let { msg ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = vm::dismissAlert,
                title = { Text("저장하지 못했어요", fontSize = 16.sp) },
                text = { Text(msg, fontSize = 13.sp) },
                confirmButton = { androidx.compose.material3.TextButton(onClick = vm::dismissAlert) { Text("확인") } },
            )
        }
        state.editTime?.let { id ->
            state.graph.byId[id]?.let { b -> RecordTimeDialog(b, state.graph, onCancel = vm::cancelTime, onSave = { at -> vm.saveTime(id, at) }) }
        }
        // 공유 시트(2026-11-13)
        state.shareSheet?.let { rootId -> ShareSheet(rootId, state, vm) }
        state.confirmDelete?.let { id ->
            state.graph.byId[id]?.let { b ->
                val canAll = b.mine && !state.graph.children[b.id].isNullOrEmpty()
                DeleteDialog(b, state.graph, onCancel = vm::cancelDelete, onDelete = vm::deleteBlock, onDeleteAll = if (canAll) ({ vm.deleteTree(b.id) }) else null)
            }
        }
        state.toast?.let {
            Text(
                it,
                color = Color.White,
                fontSize = 13.sp,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 56.dp)
                    .clip(RoundedCornerShape(999.dp)).background(Color(0xFF1B1C1A)).padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }

    // 통계 페이지(2026-11-11): 전체 화면 창. 기록을 누르면 닫고 그 기록의 원자 보기.
    state.stats?.let { (id, scope) ->
        state.graph.byId[id]?.let { b ->
            // 길 찾기 통계(2026-11-16, 5단계): 이 기록과 하위 기록 두 탭. 예전 통계 화면은 쓰지 않는다.
            PathStatsScreen(state.graph, b, kids = scope == com.arch.sns.core.domain.graph.StatsScope.Children, onClose = vm::closeStats)
        } ?: LaunchedEffect(id) { vm.closeStats() }
    }

    // 블록 시트: 절반 높이로 열리고, 끌어 올리면 전체 화면(상단 바까지 덮음), 끌어 내리면 닫힘.
    val sheetBlock = state.sheet?.let { state.graph.byId[it] }
    if (sheetBlock != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
        ModalBottomSheet(
            onDismissRequest = vm::closeSheet,
            sheetState = sheetState,
            containerColor = Paper.white,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            scrimColor = Color.Black.copy(alpha = 0.25f),
        ) {
            // 상세 보기(2026-11-16, 시안 "원자 길 찾기"): 매거진 한 쪽처럼. 시트 밖을 누르면 닫힌다.
            DetailSheet(
                graph = state.graph,
                block = sheetBlock,
                author = state.writerOf(sheetBlock)?.let { "@$it" } ?: author,
                onClose = vm::closeSheet,
                // 시트가 전체 화면이면 편집도 전체 화면으로(2026-11-10).
                onEdit = if (!state.canEdit(sheetBlock)) null else ({
                    val full = sheetState.currentValue == SheetValue.Expanded
                    vm.closeSheet(); vm.open(sheetBlock.id); vm.startEdit(full = full)
                }),
                onDelete = if (!state.canEdit(sheetBlock)) null else ({ vm.closeSheet(); vm.askDelete(sheetBlock.id) }),
                // 공유(2026-11-16, 기록 모음 탭에서 옮김): 맨 위 기록이고 하위가 있거나 이미 공유 중이면.
                onShare = if (state.graph.parentOf(sheetBlock) == null && (sheetBlock.shareId != null || !state.graph.children[sheetBlock.id].isNullOrEmpty()))
                    ({ vm.closeSheet(); vm.openShare(sheetBlock.shareId ?: sheetBlock.id) }) else null,
                onGo = { id -> vm.closeSheet(); vm.go(id) },
                onPick = { id -> vm.pickInstance(id); vm.openSheet(id) },
                onEditTime = vm::askTime,
                onOpenUrl = { url -> runCatching { uriHandler.openUri(url) } },
            )
        }
    }

    // 편집 칸(2026-11-10): 위로 끌면 전체 화면, 아래로 끌어 내리면 저장하지 않고 닫힌다(묻지 않음).
    // 기록 시트가 전체 화면일 때 편집을 누르면 처음부터 전체 화면.
    val draft = state.edit
    if (draft != null) {
        // 처음 열 때 정한다: 전체 화면으로 열면 절반 단계를 건너뛴다(시트가 여는 애니메이션이 expand()를 덮어써서, 상태를 처음부터 정한다).
        val startFull = remember(draft.blockId) { draft.full }
        val editState = androidx.compose.runtime.key(draft.blockId, startFull) { rememberModalBottomSheetState(skipPartiallyExpanded = startFull) }
        ModalBottomSheet(
            onDismissRequest = { vm.discardEdit() },
            sheetState = editState,
            containerColor = Paper.bg,
            scrimColor = Color.Transparent,
        ) {
            EditorContent(draft, state.graph, vm)
        }
    }
}

/** + 메뉴 한 줄: 왼쪽 둥근 네모 기호, 이름(굵게)과 설명(작게). [strong]이면 기호를 하늘색으로 채운다. */
@Composable
private fun AddMenuRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, strong: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)).clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp).then(if (enabled) Modifier else Modifier.alpha(0.4f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(if (strong) Paper.accent else Paper.chip),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = if (strong) Paper.accentInk else Paper.ink, modifier = Modifier.size(18.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Paper.ink, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
            Text(sub, color = Paper.sub, fontSize = 11.5.sp)
        }
    }
}

@Composable
private fun ViewButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    // 2026-11-15: 배경 없는 아이콘(34dp, 누르는 영역은 원 전체). 켜지면 하늘색 + 아래 점.
    Box(
        Modifier.size(34.dp).clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (on) Paper.accent else GraphColors.label.copy(alpha = 0.78f), modifier = Modifier.size(18.dp))
        if (on) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp).size(4.dp).clip(CircleShape).background(Paper.accent))
    }
}

@Composable
private fun Hud(text: String, modifier: Modifier) {
    Text(
        text,
        color = GraphColors.muted,
        fontSize = 11.sp,
        modifier = modifier.padding(12.dp).navigationBarsPadding().clip(RoundedCornerShape(999.dp)).background(GraphColors.canvas.copy(alpha = 0.8f)).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** 아래 입력줄(2026-11-15). 우주 보기와 목록 보기가 함께 쓴다. */
@Composable
private fun OmniFor(state: GraphUiState, vm: GraphViewModel, onNewRecord: (String?, String?) -> Unit, onTyping: (Boolean) -> Unit, modifier: Modifier) {
    val tabIds = remember(state.graph, state.tab) { state.tab?.let { tabBlocks(state.graph, it) }?.map { it.id }?.toSet() }
    Omnibox(
        graph = state.graph,
        tab = tabIds,
        tabName = state.tabs.firstOrNull { it.key == state.tab }?.name,
        groupName = { id ->
            val g = state.graph.galaxyOf[id]?.let { state.graph.galaxies.getOrNull(it) }
            val key = when { g == null -> null; g.isField -> FIELD_TAB; else -> (g.core ?: g.blocks.firstOrNull())?.id }
            state.tabs.firstOrNull { it.key == key }?.name.orEmpty()
        },
        onOpen = vm::open,
        onAddSame = { id -> onNewRecord(id, null) },
        onLocate = vm::locate,
        onNew = { t -> onNewRecord(null, t.ifBlank { null }) },
        onTyping = onTyping,
        modifier = modifier.fillMaxWidth().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
    )
}
