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
    topBar: @Composable (onNewBlock: () -> Unit) -> Unit,
) {
    val vm = viewModel<GraphViewModel>(factory = viewModelFactory { initializer { GraphViewModel(repository) } })
    val state by vm.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().background(GraphColors.canvas)) {
        topBar { vm.startNew() }
        GraphScreen(state, vm, author, Modifier.weight(1f))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GraphScreen(state: GraphUiState, vm: GraphViewModel, author: String, modifier: Modifier = Modifier) {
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
    var counts by remember { mutableStateOf(Triple(0, 0, 0)) }
    var cardH by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(state)

    // 시간: 전체 화면 회전은 원자 보기·찾기·가까이 확대·회전 멈춤이면 멈춘다. 흐르는 점은 계속.
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L && motion) {
                    val dt = ((now - last) / 1e9f).coerceAtMost(0.05f)
                    val s = current
                    val paused = !s.rotating || s.focus != null || s.search != null || levelOf(s.layout, camera) == Level.Close
                    if (!paused) simT.floatValue += dt
                    flowT.floatValue += dt
                    if (s.focus != null && s.rotating && s.edit == null) atomT.floatValue += dt
                }
                last = now
            }
        }
    }

    fun fitAll() {
        val (w, h) = size
        if (w <= 0f) return
        val b = state.layout.bounds()
        camera.x = (b[0] + b[2]) / 2
        camera.y = (b[1] + b[3]) / 2
        camera.s = min(w / (b[2] - b[0]), h / (b[3] - b[1])) * 0.92f
    }

    fun fitFirst() {
        val (w, h) = size
        val g = state.layout.galaxies.firstOrNull() ?: return
        camera.x = g.x
        camera.y = g.y
        camera.s = min(w, h) * 0.46f / g.radius
    }

    // 처음 열 때: 가장 최근에 고친 블록의 은하.
    LaunchedEffect(state.loading, size) {
        if (!fitted && !state.loading && size.first > 0f && state.graph.blocks.isNotEmpty()) {
            val recent = state.graph.blocks.maxByOrNull { it.updatedAt }
            val gi = recent?.let { state.layout.blocks[it.id]?.galaxy } ?: 0
            val g = state.layout.galaxies.getOrNull(gi)
            if (g != null) {
                camera.x = g.x; camera.y = g.y; camera.s = min(size.first, size.second) * 0.46f / g.radius
            } else fitFirst()
            fitted = true
        }
    }

    // 위치 보기: 그 블록을 가운데, 화면에 블록이 20개 안팎 보이게(0.4초).
    LaunchedEffect(state.locate) {
        val id = state.locate ?: return@LaunchedEffect
        val (w, h) = size
        val p = state.layout.position(id, simT.floatValue)
        if (p != null && w > 0f) {
            val target = scaleFor(state.layout, id, simT.floatValue, w, h)
            val ax = Animatable(camera.x); val ay = Animatable(camera.y); val asc = Animatable(camera.s)
            launch { ax.animateTo(p.first, tween(400)) { camera.x = value } }
            launch { ay.animateTo(p.second, tween(400)) { camera.y = value } }
            asc.animateTo(target, tween(400)) { camera.s = value }
        }
        vm.located()
    }

    LaunchedEffect(state.toast) {
        if (state.toast != null) { delay(1800); vm.toastShown() }
    }

    Box(modifier.fillMaxSize().onSizeChanged { size = it.width.toFloat() to it.height.toFloat() }) {
        val atom = atomOf(state)
        val searchView = state.search?.let { searchViewOf(state.graph, it) }
        when {
            atom != null -> {
                val records = state.graph.sameRecords(atom.core).takeIf { state.edit == null }.orEmpty()
                val prev = records.getOrNull(records.indexOfFirst { it.id == atom.core.id } - 1)?.fields?.associate { it.key to it.text }.orEmpty()
                AtomView(
                    atom = atom,
                    atomT = atomT,
                    flowT = flowT,
                    motion = motion,
                    hideOthers = state.hideOthers,
                    editing = state.edit != null,
                    activeRow = state.edit?.active,
                    previous = prev,
                    topPad = cardH + 24 * density,
                    bottomPad = (if (state.edit != null) size.second * 0.5f else if (records.isNotEmpty()) 96 * density else 36 * density),
                    onTap = { t ->
                        when (t) {
                            AtomTap.Core -> vm.openSheet(atom.core.id)
                            is AtomTap.Block -> vm.open(t.id)
                            is AtomTap.Row -> vm.focusRow(t.index)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                AtomCard(
                    block = atom.core,
                    path = state.graph.ancestors(atom.core).take(2).reversed(),
                    author = author,
                    canBack = state.history.isNotEmpty(),
                    editing = state.edit != null,
                    onBack = vm::back,
                    onEdit = { vm.startEdit() },
                    onLocate = { vm.locate(atom.core.id) },
                    onClose = vm::closeFocus,
                    onOpen = vm::open,
                    onSheet = { vm.openSheet(atom.core.id) },
                    modifier = Modifier.padding(12.dp).fillMaxWidth().onSizeChanged { cardH = it.height },
                )
                if (records.isNotEmpty()) {
                    RecordLine(records, atom.core.id, vm::open, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 34.dp))
                }
                val (up, down, links) = atomCounts(state.graph, atom.core)
                Hud("상위 $up · 하위 $down · 링크 $links", Modifier.align(Alignment.BottomStart))
            }
            searchView != null || state.search != null -> {
                if (searchView != null) {
                    SearchCanvas(
                        view = searchView,
                        graph = state.graph,
                        flowT = flowT,
                        motion = motion,
                        topPad = 110 * density,
                        onGroup = vm::pickGroup,
                        onBlock = vm::open,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(Modifier.fillMaxSize().background(Color(0xFF0B1020)))
                }
                SearchBar(state.search ?: SearchState(), vm::query, vm::searchBack, vm::closeSearch, Modifier.padding(12.dp).fillMaxWidth())
            }
            state.loading -> Unit
            state.graph.blocks.isEmpty() -> EmptyState(vm::startNew, Modifier.align(Alignment.Center))
            else -> {
                Universe(
                    graph = state.graph,
                    layout = state.layout,
                    camera = camera,
                    simT = simT,
                    flowT = flowT,
                    motion = motion,
                    highlight = null,
                    onTap = { id -> if (id != null) vm.open(id) },
                    onCounts = { s, g, l -> counts = Triple(s, g, l) },
                    modifier = Modifier.fillMaxSize(),
                )
                Row(Modifier.padding(12.dp).align(Alignment.TopStart)) {
                    Row(
                        Modifier.shadow(8.dp, RoundedCornerShape(999.dp)).clip(RoundedCornerShape(999.dp)).background(Paper.bg)
                            .clickable(onClick = vm::startSearch).padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(GraphIcons.Search, contentDescription = null, tint = Paper.ink, modifier = Modifier.size(15.dp))
                        Text(" 찾기", color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
                Hud("블록 ${counts.first} · 무리 ${counts.second} · 링크 ${counts.third}", Modifier.align(Alignment.BottomStart))
            }
        }
        // 보기 버튼(오른쪽 아래): 회전 멈추기, 다른 블록 숨기기(원자 보기) 또는 전체 보기.
        val showControls = state.edit == null && state.search == null && state.graph.blocks.isNotEmpty() && !state.loading
        if (showControls) {
            val hasRecords = atom != null && state.graph.sameRecords(atom.core).isNotEmpty()
            Column(
                Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = if (hasRecords) 104.dp else 40.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ViewButton(if (state.rotating) GraphIcons.Pause else GraphIcons.Play, if (state.rotating) "회전 멈추기" else "다시 돌리기", !state.rotating, vm::toggleRotate)
                if (atom != null) {
                    ViewButton(GraphIcons.Eye, if (state.hideOthers) "다른 블록 보이기" else "다른 블록 숨기기", state.hideOthers, vm::toggleHide)
                } else {
                    ViewButton(GraphIcons.Fit, "전체 보기", false) { fitAll() }
                }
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

    // 블록 시트: 절반 높이로 열리고, 끌어 올리면 전체 화면(상단 바까지 덮음), 끌어 내리면 닫힘.
    val sheetBlock = state.sheet?.let { state.graph.byId[it] }
    if (sheetBlock != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
        ModalBottomSheet(
            onDismissRequest = vm::closeSheet,
            sheetState = sheetState,
            containerColor = Paper.white,
            scrimColor = Color.Black.copy(alpha = 0.25f),
        ) {
            SheetContent(
                graph = state.graph,
                block = sheetBlock,
                author = author,
                full = sheetState.currentValue == SheetValue.Expanded,
                onOpen = { id -> vm.closeSheet(); vm.open(id) },
                onEdit = { vm.closeSheet(); if (state.focus != sheetBlock.id) vm.open(sheetBlock.id); vm.startEdit() },
                onParent = { vm.closeSheet(); if (state.focus != sheetBlock.id) vm.open(sheetBlock.id); vm.startEdit(upFirst = true) },
                onAddChild = { vm.closeSheet(); vm.startNew(sheetBlock.id) },
                onClose = vm::closeSheet,
            )
        }
    }

    // 편집 칸: 블록 시트와 같이 끌어 올리면 전체 화면, 내리면 닫힘(고친 게 있으면 묻는다).
    val draft = state.edit
    if (draft != null) {
        val dirty by rememberUpdatedState(draft.dirty && (!draft.isNew || draft.title.isNotBlank() || draft.rows.any { it.kind != "parent" }))
        val editState = rememberModalBottomSheetState(
            skipPartiallyExpanded = false,
            confirmValueChange = { v ->
                if (v == SheetValue.Hidden && dirty) { vm.requestCloseEdit(); false } else true
            },
        )
        ModalBottomSheet(
            onDismissRequest = { vm.requestCloseEdit() },
            sheetState = editState,
            containerColor = Paper.bg,
            scrimColor = Color.Transparent,
        ) {
            EditorContent(draft, state.graph, vm)
        }
    }
}

@Composable
private fun ViewButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).shadow(8.dp, CircleShape).clip(CircleShape)
            .background(if (on) Paper.accent else Paper.bg)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (on) Paper.accentInk else Paper.ink, modifier = Modifier.size(18.dp))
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
