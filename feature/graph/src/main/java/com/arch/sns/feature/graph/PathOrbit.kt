package com.arch.sns.feature.graph

import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.PlanStatus
import com.arch.sns.core.domain.graph.RecordDetail
import com.arch.sns.core.domain.graph.RecordPath
import com.arch.sns.core.domain.graph.RecordSubtitle
import com.arch.sns.core.domain.graph.ReorderDrop
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 궤도: 큰 원의 아랫부분에 칸 5개(가운데가 크다), 좌우로 밀어 넘긴다.
 * 칸: 탭=들어가기(찾기 중이면 절반 상세), 꾹=메뉴, 꾹한 채 위=같은 기록 추가, 끌기=자리 옮기기.
 * 다른 원자 **위**에 놓으면 하위로 넣기(대상이 살짝 커지고 진동, 2026-11-23).
 * 편집은 메뉴 연필(2026-11-19). 찾기 중 들어가기는 꾹 메뉴(2026-11-23).
 */
@Composable
internal fun Orbit(
    slots: List<RecordPath.Slot>,
    key: String,
    width: androidx.compose.ui.unit.Dp,
    itemY: androidx.compose.ui.unit.Dp,
    addLabel: String,
    onItem: (RecordPath.Group) -> Unit,
    onAdd: () -> Unit,
    onAddSame: (RecordPath.Group) -> Unit,
    onDelete: (RecordPath.Group) -> Unit,
    /** 꾹 메뉴 편집(2026-11-19). */
    onEdit: (RecordPath.Group) -> Unit = {},
    onExport: (RecordPath.Group) -> Unit = {},
    onInvite: (RecordPath.Group) -> Unit = {},
    /** 꾹 메뉴 설정(2026-11-18): 자료형 추가 시트. */
    onSettings: (RecordPath.Group) -> Unit = {},
    /** 기록 복사(2026-11-24). */
    onCopy: (RecordPath.Group) -> Unit = {},
    /** 이 기록 아래에 붙여넣기. null이면 메뉴에 안 둠. */
    onPaste: ((RecordPath.Group) -> Unit)? = null,
    /** 찾기 중 꾹 메뉴「들어가기」(2026-11-23). null이면 메뉴에 안 둠. */
    onEnter: ((RecordPath.Group) -> Unit)? = null,
    /** 꾹 메뉴 열림·닫힘(2026-11-19): 검색창 잠시 숨기기. */
    onMenuOpen: (Boolean) -> Unit = {},
    onSetStatus: (RecordPath.Group, PlanStatus) -> Unit = { _, _ -> },
    canEdit: (GraphBlock) -> Boolean = { true },
    /** 꾹 눌러 끌어 자리 옮기기(2026-11-16). null이면 옮기지 않는다(찾기 결과). */
    onMove: ((from: Int, to: Int) -> Unit)? = null,
    /** 다른 원자 위에 놓아 하위로 넣기(2026-11-23). null이면 넣기 없음. */
    onNest: ((from: Int, into: Int) -> Unit)? = null,
    /** 화면 크기 대응(2026-11-17, 도메인 PathSizing): 반지름, 칸 사이 각도, 가운데에서 몇 칸까지 그리나. 기본은 폰 값. */
    radius: androidx.compose.ui.unit.Dp = width * 0.95f,
    step: Float = 0.30f,
    reach: Float = 2.6f,
    /** Fold·Tablet: 구슬·글자를 조금 키움(2026-11-17). */
    large: Boolean = false,
    /**
     * 찾기 중이면 항목 힌트(2026-11-22·23: 가운데뿐 아니라 옆 칸도, 이름+값).
     * null이면 안 그림(기록 안·처음 화면).
     */
    fieldHintQuery: String? = null,
    /** 찾기 중 상위 타이틀(구분용, 2026-11-23). */
    pathHint: ((RecordPath.Group) -> String?)? = null,
    /** 찾기에서 링크 타이틀 매칭용(2026-11-24). */
    graph: ConnectionGraph? = null,
    /** `공유` 창의 SNS 이미지 카드 크레딧(2026-11-30). null이면 그 칸 없음(남의 기록). */
    shareCredit: ((RecordPath.Group) -> String?)? = null,
    /** 링크로 공개(2026-12-01). null이면 없음. */
    onPublic: ((RecordPath.Group, Boolean, Boolean) -> Unit)? = null,
    /** 꾹 메뉴 `옮기기`(2026-12-07): 다른 기록(폴더) 고르기. null이면 없음. */
    onMoveTo: ((RecordPath.Group) -> Unit)? = null,
) {
    // 햅틱(2026-11-18): 꾹 누르기 시작, 끌기 끝, 기준 넘음, 확정에 짧게.
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val ball = if (large) 60.dp else 52.dp
    val glow = if (large) 92.dp else 80.dp
    val titleW = if (large) 168.dp else OrbitTitleWidth
    val titleSp = if (large) 15.sp else 13.sp
    val metaSp = if (large) 11.5.sp else 10.sp
    val addSp = if (large) 13.sp else 12.sp
    val plusSp = if (large) 28.sp else 24.sp
    val count = slots.size
    var dragging by remember(key) { mutableStateOf<Int?>(null) }
    var dragDx by remember(key) { mutableStateOf(0f) }
    /** 끌기 시작할 때의 궤도 위치(2026-11-24). 가장자리에서 궤도가 저절로 넘어가면 그만큼 끈 거리에 더한다. */
    var dragStartPos by remember(key) { mutableStateOf(0f) }
    /** 꾹 중 위/아래 밀기 강조: 칸 index → 말. */
    var swipeHint by remember(key) { mutableStateOf<Pair<Int, String>?>(null) }
    /** 손가락이 닿아 있는 동안만 위·아래 화살표(2026-11-17). 떼면 지움. */
    var pressIdx by remember(key) { mutableStateOf<Int?>(null) }
    val glitter = twinkle()
    val loop = false
    val pull = 0.5f
    // 자리 기억(2026-11-22): 들어갔다 돌아오면 눌렀던 칸이 가운데. 궤도마다(key) 앱이 켜져 있는 동안.
    val pos = remember(key) { Animatable(OrbitMemory.get(key, count)) }
    LaunchedEffect(key) {
        androidx.compose.runtime.snapshotFlow { pos.value }.collect { OrbitMemory.put(key, it) }
    }
    /** 가운데가 아니면 먼저 가운데로 돌린다(2026-11-22). 이미 가운데면 바로. */
    suspend fun centerOn(idx: Int) {
        if (abs(pos.value - idx) > 0.02f) pos.animateTo(idx.toFloat(), tween(260))
    }
    var menu by remember(key) { mutableStateOf<Int?>(null) }
    // 꾹 메뉴의 `공유`(2026-11-30): 멤버 초대·내려받기를 모은 시트.
    var hubGroup by remember(key) { mutableStateOf<RecordPath.Group?>(null) }
    var imageGroup by remember(key) { mutableStateOf<RecordPath.Group?>(null) }
    hubGroup?.let { hg ->
        val credit = shareCredit?.invoke(hg)
        // 공개 상태는 지금 그래프에서(시트가 열린 채 켜고 끄면 바로 보이게).
        val live = graph?.byId?.get(hg.latest.id) ?: hg.latest
        ShareHubSheet(
            live,
            onDismiss = { hubGroup = null },
            onPublic = if (live.mine && onPublic != null) ({ on, ch -> onPublic(hg, on, ch) }) else null,
            onInvite = if (hg.latest.mine) ({ onInvite(hg) }) else null,
            onImage = if (credit != null && graph != null) ({ imageGroup = hg }) else null,
            onExport = { onExport(hg) },
        )
    }
    imageGroup?.let { ig ->
        if (graph != null) RecordShareDialog(graph, ig.latest, shareCredit?.invoke(ig)) { imageGroup = null }
    }
    // 메뉴가 열리면 검색창을 잠시 숨기고, 닫히면 원래대로(2026-11-19).
    val menuOn = menu != null
    androidx.compose.runtime.LaunchedEffect(menuOn) { onMenuOpen(menuOn) }
    androidx.compose.runtime.DisposableEffect(key) { onDispose { onMenuOpen(false) } }
    val bob = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val pxPerSlot = with(density) { (radius * step).toPx() }
    val swipeThresh = with(density) { 40.dp.toPx() }
    fun clamp(x: Float) = if (loop) x else x.coerceIn(0f, (count - 1).toFloat())

    // 이웃 비켜주기(2026-11-24): 칸마다 천천히(340ms, 부드럽게 감속) 자리를 비운다. 놓으면 바로 0으로.
    val gapAnim = remember(key, count) { List(count) { Animatable(0f) } }
    // 가장자리 넘기기(2026-11-24): 끈 원자를 화면 끝 쪽(가운데에서 1.7칸 넘게)에 두고 있으면
    // 궤도가 한 칸씩 저절로 넘어가 다음 칸들이 하나씩 들어온다. 손가락 아래 원자는 그대로.
    LaunchedEffect(dragging) {
        if (dragging == null) return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(320)
            val rel = dragDx / pxPerSlot
            val dir = when {
                rel > 1.7f -> 1
                rel < -1.7f -> -1
                else -> 0
            }
            if (dir == 0) continue
            val next = (kotlin.math.round(pos.value) + dir).coerceIn(0f, (count - 1).toFloat())
            if (next == pos.value) continue
            pos.animateTo(next, tween(380, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        }
    }

    LaunchedEffect(menu) {
        if (menu == null) {
            bob.snapTo(0f)
            return@LaunchedEffect
        }
        // 살짝 동동(2026-11-17): 위로 올렸다가 스프링으로 자리 잡기.
        bob.snapTo(0f)
        bob.animateTo(-7f, tween(110))
        bob.animateTo(0f, spring(dampingRatio = 0.38f, stiffness = Spring.StiffnessMedium))
    }

    Canvas(Modifier.fillMaxSize()) {
        val r = radius.toPx()
        drawCircle(Glass.copy(alpha = 0.05f), r, Offset(size.width / 2, itemY.toPx() - r), style = Stroke(1.dp.toPx()))
    }
    // 꾹 힌트(위·아래)가 원자와 떨어지도록 띠를 위아래로 넓힘(2026-11-17).
    val bandTop = itemY - 120.dp
    val lift = 8.dp
    Box(
        Modifier.fillMaxWidth().offset(y = bandTop).height(300.dp).pointerInput(key, count) {
            // 튕기기(12-08): 손을 뗄 때의 빠르기만큼 더 넘어간다. 살살 밀면 한두 칸, 세게 튕기면 여러 칸.
            val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
            detectHorizontalDragGestures(
                onDragStart = { tracker.resetTracking() },
                onDragEnd = {
                    val over = pos.value < -pull || pos.value > count - 1 + pull
                    if (over && slots.firstOrNull() is RecordPath.Slot.Item) onAdd()
                    // 초당 픽셀 → 초당 칸. 손가락이 오른쪽(+)이면 앞 칸(-)으로.
                    val v = -tracker.calculateVelocity().x / pxPerSlot
                    val from = pos.value
                    val target = if (over) clamp(from.roundToInt().toFloat()) else {
                        val projected = androidx.compose.animation.core.exponentialDecay<Float>(frictionMultiplier = 2.2f).calculateTargetValue(from, v)
                        clamp(projected.roundToInt().toFloat())
                    }
                    // 멀리 갈수록 조금 더 오래(칸마다 60ms, 220~900ms), 끝에서 천천히 멈춤.
                    val ms = (220 + kotlin.math.abs(target - from) * 60f).toInt().coerceAtMost(900)
                    scope.launch { pos.animateTo(target, tween(ms, easing = androidx.compose.animation.core.LinearOutSlowInEasing)) }
                },
                onHorizontalDrag = { change, dx ->
                    tracker.addPosition(change.uptimeMillis, change.position)
                    change.consume()
                    menu = null
                    pressIdx = null
                    swipeHint = null
                    val outside = pos.value < 0f || pos.value > count - 1f
                    val next = (pos.value - dx / pxPerSlot * (if (outside) 0.5f else 1f)).coerceIn(-0.9f, count - 1 + 0.9f)
                    scope.launch { pos.snapTo(next) }
                },
            )
        },
    ) {
        val p = pos.value
        val base = floor(p).toInt()
        // 끈 거리 + 저절로 넘어간 만큼(2026-11-24). 판정·그리기·놓기가 같은 값.
        val effDx = dragDx + (p - dragStartPos) * pxPerSlot
        // 끄는 동안 놓을 칸(2026-11-23): 이웃이 비울 자리. ReorderDrop과 커밋이 같은 판정.
        // 다른 원자 **위**면 하위로 넣기(자리 비움 대신 대상 확대·진동).
        val dragFrom = dragging
        val nestInto = if (dragFrom != null && onNest != null) {
            ReorderDrop.nestIndex(dragFrom, effDx, pxPerSlot, count)
        } else -1
        val dragTo = if (dragFrom != null && onMove != null && nestInto < 0) {
            ReorderDrop.indexByDelta(dragFrom, effDx, pxPerSlot, count)
        } else -1
        // 넣기 대상이 바뀌면 짧게 진동(들어가려는 표시, 2026-11-23).
        androidx.compose.runtime.LaunchedEffect(nestInto) {
            if (nestInto >= 0) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.Confirm)
        }
        androidx.compose.runtime.LaunchedEffect(dragFrom, dragTo, nestInto) {
            gapAnim.forEachIndexed { i, a ->
                val target = if (dragFrom != null && nestInto < 0 && dragTo >= 0) ReorderDrop.gapSlots(dragFrom, dragTo, i).toFloat() else 0f
                if (dragFrom == null) a.snapTo(0f)
                else if (a.targetValue != target) launch { a.animateTo(target, tween(340, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
            }
        }
        val span = kotlin.math.ceil(reach).toInt() + 1
        // 끄는 원자는 궤도가 넘어가도 늘 그린다(손가락 아래, 2026-11-24).
        val ks = ((base - span)..(base + span)).toMutableList().apply { if (dragFrom != null && dragFrom !in this) add(dragFrom) }
        for (k in ks) {
            val idx = if (loop) Math.floorMod(k, count) else k
            // 자리 비움(2026-11-23): 놓을 칸 사이 이웃이 한 칸씩 밀려 빈자리가 보인다. 넣기 중에는 안 밈.
            val gap = if (idx in 0 until count) gapAnim.getOrNull(idx)?.value ?: 0f else 0f
            val held = dragFrom != null && idx == dragFrom
            // 끄는 원자: 끌기 시작한 궤도 위치 기준 + 손가락 거리(저절로 넘어가도 손가락 아래 그대로).
            val d = if (held) k - dragStartPos else k - p + gap
            if (abs(d) > reach && !held) continue
            if (idx !in 0 until count) {
                val over = if (k < 0) -p else p - (count - 1)
                if ((k == -1 || k == count) && over > 0.05f && slots.firstOrNull() is RecordPath.Slot.Item) {
                    val th = d * step
                    val gx = radius * sin(th)
                    val gy = itemY - radius * (1f - cos(th))
                    val ready = over >= pull
                    Column(
                        Modifier.align(Alignment.TopCenter)
                            .offset { IntOffset(gx.roundToPx(), (gy - 28.dp - lift - bandTop).roundToPx()) }
                            .width(titleW).alpha((over / pull).coerceIn(0f, 1f)),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.size(ball).clip(CircleShape).background(if (ready) Paper.accent else Paper.accent.copy(alpha = 0.35f)),
                            contentAlignment = Alignment.Center,
                        ) { Text("+", color = Paper.accentInk, fontSize = plusSp, fontWeight = FontWeight.Medium) }
                        Spacer(Modifier.height(6.dp))
                        Text(if (ready) "놓으면 $addLabel" else "추가하려면\n더 당겨주세요", color = GraphColors.label, fontSize = addSp, lineHeight = (if (large) 18 else 16).sp, maxLines = 2, textAlign = TextAlign.Center)
                    }
                }
                continue
            }
            val th = d * step
            val x = radius * sin(th)
            val y = itemY - radius * (1f - cos(th))
            // 원근(2026-11-17): 가운데만 조금 크고 옆은 살짝 줄임. 넓은 화면도 2칸에서 끊지 않되 대비는 약하게.
            val near = abs(d)
            val sc = (1f - 0.08f * near).coerceAtLeast(0.72f)
            val fade = if (abs(d) > reach - 0.6f) (reach - abs(d)) / 0.6f else 1f
            val a = ((1f - 0.08f * near) * fade).coerceIn(0f, 1f)
            val pressingSlot = pressIdx == idx
            val nestTarget = nestInto == idx
            // 넣기 대상: 살짝 커짐(2026-11-23). 끄는 칸은 1.1배 유지.
            val scaleMul = when {
                dragging == idx -> 1.1f
                nestTarget -> 1.18f
                else -> 1f
            }
            Column(
                Modifier.align(Alignment.TopCenter)
                    .offset {
                        // 꾹: 16dp 아래. 가로 끌기: 따라다니며 10dp 위(2026-11-17).
                        val dy = (y - 28.dp - 14.dp - lift - bandTop).roundToPx() +
                            when {
                                dragging == idx -> -10.dp.roundToPx()
                                pressingSlot -> 16.dp.roundToPx()
                                else -> 0
                            }
                        IntOffset(x.roundToPx() + (if (dragging == idx) dragDx.roundToInt() else 0), dy)
                    }
                    .zIndex(if (dragging == idx || nestTarget || menu == idx || pressingSlot) 2f else 0f)
                    .width(titleW).scale(sc * scaleMul).alpha(a)
                    .padding(top = 18.dp, bottom = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when (val s = slots[idx]) {
                    is RecordPath.Slot.Item -> {
                        val face = remember(s.group, fieldHintQuery, graph) {
                            if (fieldHintQuery != null) s.group.faceForSearch(fieldHintQuery, graph) else s.group.latest
                        }
                        val gc = GraphColors.keyword(face.keyword)
                        val pulse = 0.5f + 0.5f * kotlin.math.sin((glitter + idx * 0.37f) * 2f * Math.PI.toFloat()).toFloat()
                        val pressing = pressingSlot
                        val tapHint = if (fieldHintQuery != null) "탭하면 상세 엿보기" else "탭하면 들어가기"
                        // 원·타이틀만 제스처. 상태 드롭은 아래 따로(먹히지 않게, 2026-11-17).
                        Column(
                            Modifier
                                .semantics { contentDescription = "$tapHint. 꾹 누르면 메뉴. 꾹한 채 위=같은 기록 추가. 끌면 자리 옮기기. 다른 원자 위에 놓으면 하위로 넣기" }
                                .pointerInput(idx, slots, onMove != null, onNest != null, swipeThresh) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        var moved = false
                                        val up = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                            var u: androidx.compose.ui.input.pointer.PointerInputChange? = null
                                            while (true) {
                                                val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                                if (!c.pressed) { u = c; break }
                                                val delta = c.position - down.position
                                                if (delta.getDistance() > viewConfiguration.touchSlop) {
                                                    moved = true
                                                    break
                                                }
                                            }
                                            u
                                        }
                                        when {
                                            moved -> Unit
                                            up != null -> {
                                                up.consume()
                                                // 옆 칸을 누르면 가운데로 돌린 뒤 들어간다(2026-11-22).
                                                if (menu != null) menu = null
                                                else scope.launch { centerOn(idx); onItem(s.group) }
                                            }
                                            else -> {
                                                // 꾹하는 동안은 위(추가) 힌트만. 편집은 메뉴 연필(2026-11-19).
                                                // 가로는 실제로 끌 때만 떠서 움직임(꾹만으로 원자 위치를 바꾸지 않음).
                                                menu = null
                                                pressIdx = idx
                                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                                // 옆 칸을 꾹 누르면 누른 채로 가운데로 돌린다(메뉴·힌트도 가운데에서, 2026-11-22).
                                                scope.launch { centerOn(idx) }
                                                swipeHint = null
                                                dragging = null
                                                dragDx = 0f
                                                var totalX = 0f
                                                var totalY = 0f
                                                try {
                                                    while (true) {
                                                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                                        if (!c.pressed) { c.consume(); break }
                                                        totalX += c.positionChange().x
                                                        totalY += c.positionChange().y
                                                        c.consume()
                                                        if (totalY < 0 && abs(totalY) > abs(totalX) && abs(totalY) > swipeThresh * 0.45f) {
                                                            dragging = null
                                                            dragDx = 0f
                                                            swipeHint = idx to "같은 기록 추가"
                                                        } else {
                                                            swipeHint = null
                                                            if ((onMove != null || onNest != null) && abs(totalX) > viewConfiguration.touchSlop && abs(totalX) >= abs(totalY)) {
                                                                if (dragging == null) dragStartPos = pos.value
                                                                dragging = idx
                                                                dragDx = totalX
                                                            }
                                                        }
                                                    }
                                                    val addUp = totalY < 0 && abs(totalY) > abs(totalX) && abs(totalY) > swipeThresh
                                                    // 저절로 넘어간 만큼 더해서 판정(2026-11-24): 깊숙이 넣어도 취소되지 않게.
                                                    val moved = totalX + (if (dragging != null) (pos.value - dragStartPos) * pxPerSlot else 0f)
                                                    val nest = if (onNest != null) ReorderDrop.nestIndex(idx, moved, pxPerSlot, count) else -1
                                                    val to = ReorderDrop.indexByDelta(idx, moved, pxPerSlot, count)
                                                    when {
                                                        addUp -> {
                                                            menu = null
                                                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.Confirm)
                                                            onAddSame(s.group)
                                                        }
                                                        onNest != null && nest >= 0 -> {
                                                            menu = null
                                                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.Confirm)
                                                            onNest(idx, nest)
                                                        }
                                                        onMove != null && abs(moved) > viewConfiguration.touchSlop && to != idx -> {
                                                            menu = null
                                                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.GestureEnd)
                                                            onMove(idx, to)
                                                            scope.launch { pos.snapTo(to.toFloat()) }
                                                        }
                                                        else -> menu = idx
                                                    }
                                                } finally {
                                                    pressIdx = null
                                                    swipeHint = null
                                                    dragging = null
                                                    dragDx = 0f
                                                }
                                            }
                                        }
                                    }
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            // 위 힌트는 오버레이로(레이아웃에 넣으면 원자가 아래로 밀림, 2026-11-17).
                            Box(contentAlignment = Alignment.TopCenter) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(Modifier.size(ball), contentAlignment = Alignment.Center) {
                                        Canvas(Modifier.requiredSize(glow)) {
                                            drawCircle(Brush.radialGradient(listOf(gc.copy(alpha = 0.22f + 0.18f * pulse), gc.copy(alpha = 0f))))
                                        }
                                        Ball(face, ball)
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    // 분류(확장자, 12-07): 타이틀 위 작은 글자. 정렬(분류순)이 눈에 보이게.
                                    if (face.keyword.isNotBlank()) {
                                        Text(
                                            face.keyword,
                                            color = GraphColors.keyword(face.keyword),
                                            fontSize = metaSp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                    Text(
                                        orbitTitle(face.title),
                                        color = GraphColors.label,
                                        fontSize = titleSp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Clip,
                                        textAlign = TextAlign.Center,
                                    )
                                    // 찾기: 상위 경로 + 항목 힌트(이름·값). 옆 칸도 구분을 위해 그림(2026-11-23).
                                    if (fieldHintQuery != null) {
                                        val parentTitle = pathHint?.invoke(s.group)
                                        if (!parentTitle.isNullOrBlank()) {
                                            Text(
                                                parentTitle,
                                                color = GraphColors.muted.copy(alpha = if (near < 0.35f) 0.9f else 0.65f),
                                                fontSize = metaSp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                softWrap = false,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.padding(top = 2.dp).fillMaxWidth(),
                                            )
                                        }
                                        // 요약·본문에만 걸렸으면 그 자리 한 줄(2026-11-30), 아니면 항목 힌트.
                                        val hints = remember(face.id, face.wire, face.body, face.subtitle, fieldHintQuery) {
                                            com.arch.sns.core.domain.graph.RecordQuery.snippet(face, fieldHintQuery, max = 18)?.let { listOf(it) }
                                                ?: RecordDetail.previewHints(face, fieldHintQuery, labeled = true)
                                        }
                                        if (hints.isNotEmpty()) {
                                            Text(
                                                hints.joinToString("   "),
                                                color = GraphColors.muted.copy(alpha = if (near < 0.35f) 1f else 0.7f),
                                                fontSize = metaSp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                softWrap = false,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.padding(top = 1.dp).fillMaxWidth(),
                                            )
                                        }
                                    }
                                }
                                // 꾹 중 위 `↑ +` 안내는 뺌(2026-11-30, 사용자 요청). 위로 밀어 같은 기록 추가는 그대로.
                            }
                        }
                        PlanWhenLabel(
                            block = face,
                            canEdit = canEdit(face),
                            onStatus = { menu = null; onSetStatus(s.group, it) },
                            onOpen = { menu = null },
                            fontSize = metaSp,
                        )
                    }
                    RecordPath.Slot.Add -> {
                        Column(
                            Modifier
                                .semantics { contentDescription = "$addLabel 추가" }
                                .pointerInput(idx) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        val up = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                            var u: androidx.compose.ui.input.pointer.PointerInputChange? = null
                                            while (true) {
                                                val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                                if (!c.pressed) { u = c; break }
                                                if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                                            }
                                            u
                                        }
                                        if (up != null) { up.consume(); onAdd() }
                                    }
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                Modifier.size(ball).clip(CircleShape).background(Paper.accent),
                                contentAlignment = Alignment.Center,
                            ) { Text("+", color = Paper.accentInk, fontSize = plusSp, fontWeight = FontWeight.Medium) }
                            Spacer(Modifier.height(6.dp))
                            Text(addLabel, color = GraphColors.muted, fontSize = addSp, maxLines = 1)
                        }
                    }
                }
            }
        }
        // 꾹 메뉴(12-08 다시): **구슬을 감싸는 고리**에 작은 기호(26dp)와 이름. 한 줄로 늘어놓으면 폰 폭을 넘었다.
        // 아래(타이틀 자리)는 비우고 왼쪽 아래 → 위 → 오른쪽 아래로 돈다. `들어가기`는 찾기 중에만(평소엔 누르면 들어감).
        val m = menu
        val ms = m?.let { slots.getOrNull(it) } as? RecordPath.Slot.Item
        if (m != null && ms != null) {
            val d = m - p
            val th = d * step
            val mx = radius * sin(th)
            // 구슬 가운데(띠 좌표): 칸 위쪽 + 위 여백 18dp + 구슬 반지름.
            val cy = itemY - radius * (1f - cos(th)) - 28.dp - 14.dp - lift - bandTop + 18.dp + ball / 2
            val g = ms.group
            val editable = canEdit(g.latest)
            val items = buildList {
                // 찾기 중에만(12-08): 찾기에서는 누르면 절반 상세가 열려서 들어갈 길이 이것뿐. 평소에는 누르면 들어가니 없음.
                if (onEnter != null) add(MenuItem(GraphIcons.Orbit, "들어가기", Paper.accent, Paper.accentInk) { onEnter(g) })
                if (editable) add(MenuItem(GraphIcons.Edit, "편집", Paper.accent, Paper.accentInk) { onEdit(g) })
                if (onMoveTo != null && editable) add(MenuItem(GraphIcons.Move, "옮기기", Glass.copy(alpha = 0.16f), GraphColors.label) { onMoveTo(g) })
                add(MenuItem(GraphIcons.Copy, "복사", Glass.copy(alpha = 0.16f), GraphColors.label) { onCopy(g) })
                if (onPaste != null && editable) add(MenuItem(GraphIcons.Paste, "붙여넣기", Glass.copy(alpha = 0.16f), GraphColors.label) { onPaste(g) })
                // 꾹 메뉴 정리(2026-11-30): 내려받기·멤버 초대는 `공유` 시트로, 자료형은 상세 도구 줄로.
                add(MenuItem(GraphIcons.ShareOut, "공유", Glass.copy(alpha = 0.16f), GraphColors.label) { hubGroup = g })
                add(MenuItem(GraphIcons.Trash, "삭제", Glass.copy(alpha = 0.16f), StatusColors.dangerOnDark, danger = true) { onDelete(g) })
            }
            // 고리: 구슬 가운데에서 반지름 50dp(넓은 화면 56). 150°(왼쪽 아래)에서 위를 지나 30°(오른쪽 아래)까지 240°를 고르게.
            // 화면 좌표라 270°가 위. 아래 120°는 타이틀이 있어 비운다.
            val arcR = if (large) 56.dp else 50.dp
            val dot = 26.dp
            val n = items.size
            val from = 150f
            val span = 240f
            val step2 = if (n > 1) span / (n - 1) else 0f
            items.forEachIndexed { k, item ->
                val a = Math.toRadians((from + k * step2).toDouble())
                val dx = mx + arcR * kotlin.math.cos(a).toFloat()
                val dy = cy + arcR * kotlin.math.sin(a).toFloat()
                // 펼쳐질 때 차례로(30ms씩) 구슬에서 나오듯.
                val shown = remember(m) { androidx.compose.animation.core.Animatable(0f) }
                LaunchedEffect(m) { kotlinx.coroutines.delay(k * 30L); shown.animateTo(1f, tween(160)) }
                Box(
                    Modifier.align(Alignment.TopCenter)
                        .offset { IntOffset((mx + (dx - mx) * shown.value).roundToPx(), (cy + (dy - cy) * shown.value - dot / 2).roundToPx() + bob.value.roundToInt()) }
                        .graphicsLayer { alpha = shown.value }
                        .zIndex(3f),
                ) {
                    ActionDot(item.icon, item.label, item.bg, item.tint, size = dot) { menu = null; item.run() }
                }
                // 이름: 고리 바깥쪽(기호에서 같은 방향으로 26dp 더), 가운데 맞춤.
                val lx = mx + (arcR + 26.dp) * kotlin.math.cos(a).toFloat()
                val ly = cy + (arcR + 22.dp) * kotlin.math.sin(a).toFloat()
                Box(
                    Modifier.align(Alignment.TopCenter)
                        .offset { IntOffset(lx.roundToPx(), (ly - 8.dp).roundToPx() + bob.value.roundToInt()) }
                        .width(64.dp).graphicsLayer { alpha = shown.value }.zIndex(3f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        item.label, color = if (item.danger) StatusColors.dangerOnDark else GraphColors.label.copy(alpha = 0.85f),
                        fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                    )
                }
            }
        }
    }
}

/** 궤도 자리 기억(2026-11-22): key → 가운데 칸 위치. 개수가 줄면 끝 칸으로. */
private object OrbitMemory {
    private val map = HashMap<String, Float>()
    fun get(key: String, count: Int): Float =
        (map[key]?.let { kotlin.math.round(it) } ?: 0f).coerceIn(0f, (count - 1).coerceAtLeast(0).toFloat())
    fun put(key: String, v: Float) { if (map.size > 300) map.clear(); map[key] = v }
}

/** 하위 궤도 칸 폭: 타이틀 15자가 들어가게(2026-11-16). */
private val OrbitTitleWidth = 148.dp

private const val OrbitTitleMax = 15

private fun orbitTitle(title: String): String =
    if (title.length <= OrbitTitleMax) title else title.take(OrbitTitleMax)

/** 궤도 원자 아래 예정·보류 표시(2026-11-17 끔: 타임라인으로 옮김). */
private const val SHOW_STATUS_IN_ORBIT = false

/**
 * 하위 줄 타이틀 아래(2026-11-17).
 * 위에서부터 **요약**(8자, 있으면) · **예정/보류** 드롭(완료면 상태 줄 없음). 둘 다 있을 수 있다.
 */
@Composable
private fun PlanWhenLabel(
    block: GraphBlock,
    canEdit: Boolean,
    onStatus: (PlanStatus) -> Unit,
    onOpen: () -> Unit = {},
    fontSize: androidx.compose.ui.unit.TextUnit = 10.sp,
) {
    val st = PlanStatus.of(block)
    val sub = RecordSubtitle.listOf(block)
    // 궤도에서는 예정·보류를 보이지 않는다(2026-11-17, 타임라인에서 보이고 바꾼다).
    val label = if (SHOW_STATUS_IN_ORBIT) st.label else ""
    if (sub == null && label.isEmpty()) return
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (sub != null) {
            Text(
                sub,
                color = GraphColors.muted,
                fontSize = fontSize,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Clip,
                textAlign = TextAlign.Center,
            )
        }
        if (label.isEmpty()) return@Column
        val color = when (st) {
            PlanStatus.Planned -> StatusColors.planned
            PlanStatus.Held -> StatusColors.held
            PlanStatus.Done -> GraphColors.muted
        }
        if (!canEdit) {
            Text(
                label,
                color = color,
                fontSize = fontSize,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = if (sub != null) 2.dp else 0.dp),
            )
            return@Column
        }
        var open by remember(block.id) { mutableStateOf(false) }
        Box(
            Modifier
                .zIndex(3f)
                .padding(top = if (sub != null) 2.dp else 0.dp),
        ) {
            Text(
                "$label ▾",
                color = color,
                fontSize = fontSize,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable {
                        onOpen()
                        open = true
                    }
                    .padding(horizontal = 6.dp, vertical = 3.dp)
                    .semantics { contentDescription = "상태 $label" },
            )
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(text = { Text("예정", color = StatusColors.plannedInk, fontSize = 13.sp) }, onClick = {
                    open = false; onStatus(PlanStatus.Planned)
                })
                DropdownMenuItem(text = { Text("보류", color = StatusColors.heldInk, fontSize = 13.sp) }, onClick = {
                    open = false; onStatus(PlanStatus.Held)
                })
                DropdownMenuItem(text = { Text("완료", fontSize = 13.sp) }, onClick = {
                    open = false; onStatus(PlanStatus.Done)
                })
            }
        }
    }
}

@Composable
private fun ActionDot(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, bg: Color, tint: Color, size: androidx.compose.ui.unit.Dp = 32.dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).background(bg).border(1.dp, Glass.copy(alpha = 0.18f), CircleShape)
            .clickable(onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.48f)) }
}

/** 꾹 메뉴 한 칸(12-08). */
private class MenuItem(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val label: String,
    val bg: Color,
    val tint: Color,
    val danger: Boolean = false,
    val run: () -> Unit,
)
