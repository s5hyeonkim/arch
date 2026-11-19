package com.arch.sns.feature.graph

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
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.PlanStatus
import com.arch.sns.core.domain.graph.RecordPath
import com.arch.sns.core.domain.graph.RecordSubtitle
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 궤도: 큰 원의 아랫부분에 칸 5개(가운데가 크다), 좌우로 밀어 넘긴다.
 * 칸: 탭=들어가기, 꾹=메뉴(편집·내보내기·삭제·초대·설정), 꾹한 채 위=같은 기록 추가, 끌기=자리 옮기기.
 * 편집은 메뉴 연필(2026-11-19): 아래로 밀기는 쓰지 않는다.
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
    onSetStatus: (RecordPath.Group, PlanStatus) -> Unit = { _, _ -> },
    canEdit: (GraphBlock) -> Boolean = { true },
    /** 꾹 눌러 끌어 자리 옮기기(2026-11-16). null이면 옮기지 않는다(찾기 결과). */
    onMove: ((from: Int, to: Int) -> Unit)? = null,
    /** 화면 크기 대응(2026-11-17, 도메인 PathSizing): 반지름, 칸 사이 각도, 가운데에서 몇 칸까지 그리나. 기본은 폰 값. */
    radius: androidx.compose.ui.unit.Dp = width * 0.95f,
    step: Float = 0.30f,
    reach: Float = 2.6f,
    /** Fold·Tablet: 구슬·글자를 조금 키움(2026-11-17). */
    large: Boolean = false,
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
    /** 꾹 중 위/아래 밀기 강조: 칸 index → 말. */
    var swipeHint by remember(key) { mutableStateOf<Pair<Int, String>?>(null) }
    /** 손가락이 닿아 있는 동안만 위·아래 화살표(2026-11-17). 떼면 지움. */
    var pressIdx by remember(key) { mutableStateOf<Int?>(null) }
    val glitter = twinkle()
    val loop = false
    val pull = 0.5f
    val pos = remember(key) { Animatable(0f) }
    var menu by remember(key) { mutableStateOf<Int?>(null) }
    val bob = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val pxPerSlot = with(density) { (radius * step).toPx() }
    val swipeThresh = with(density) { 40.dp.toPx() }
    fun clamp(x: Float) = if (loop) x else x.coerceIn(0f, (count - 1).toFloat())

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
            detectHorizontalDragGestures(
                onDragEnd = {
                    val over = pos.value < -pull || pos.value > count - 1 + pull
                    if (over && slots.firstOrNull() is RecordPath.Slot.Item) onAdd()
                    scope.launch { pos.animateTo(clamp(pos.value.roundToInt().toFloat()), tween(220)) }
                },
                onHorizontalDrag = { change, dx ->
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
        val span = kotlin.math.ceil(reach).toInt() + 1
        for (k in (base - span)..(base + span)) {
            val d = k - p
            if (abs(d) > reach) continue
            val idx = if (loop) Math.floorMod(k, count) else k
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
                    .zIndex(if (dragging == idx || menu == idx || pressingSlot) 2f else 0f)
                    .width(titleW).scale(if (dragging == idx) sc * 1.1f else sc).alpha(a)
                    .padding(top = 18.dp, bottom = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when (val s = slots[idx]) {
                    is RecordPath.Slot.Item -> {
                        val gc = GraphColors.keyword(s.group.latest.keyword)
                        val pulse = 0.5f + 0.5f * kotlin.math.sin((glitter + idx * 0.37f) * 2f * Math.PI.toFloat()).toFloat()
                        val pressing = pressingSlot
                        // 원·타이틀만 제스처. 상태 드롭은 아래 따로(먹히지 않게, 2026-11-17).
                        Column(
                            Modifier
                                .semantics { contentDescription = "탭하면 들어가기. 꾹 누르면 메뉴. 꾹한 채 위=같은 기록 추가. 끌면 자리 옮기기" }
                                .pointerInput(idx, slots, onMove != null, swipeThresh) {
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
                                                if (menu != null) menu = null
                                                else onItem(s.group)
                                            }
                                            else -> {
                                                // 꾹하는 동안은 위(추가) 힌트만. 편집은 메뉴 연필(2026-11-19).
                                                // 가로는 실제로 끌 때만 떠서 움직임(꾹만으로 원자 위치를 바꾸지 않음).
                                                menu = null
                                                pressIdx = idx
                                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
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
                                                            if (onMove != null && abs(totalX) > viewConfiguration.touchSlop && abs(totalX) >= abs(totalY)) {
                                                                dragging = idx
                                                                dragDx = totalX
                                                            }
                                                        }
                                                    }
                                                    val addUp = totalY < 0 && abs(totalY) > abs(totalX) && abs(totalY) > swipeThresh
                                                    val shift = (totalX / pxPerSlot).roundToInt()
                                                    when {
                                                        addUp -> {
                                                            menu = null
                                                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.Confirm)
                                                            onAddSame(s.group)
                                                        }
                                                        onMove != null && abs(totalX) > viewConfiguration.touchSlop && shift != 0 -> {
                                                            menu = null
                                                            val to = (idx + shift).coerceIn(0, count - 1)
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
                                        Ball(s.group.latest, ball)
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        orbitTitle(s.group.latest.title),
                                        color = GraphColors.label,
                                        fontSize = titleSp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Clip,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                                if (pressing) {
                                    SwipeCue(
                                        up = true,
                                        hot = swipeHint?.first == idx && swipeHint?.second == "같은 기록 추가",
                                        label = "추가",
                                        modifier = Modifier.offset(y = if (large) (-80).dp else (-72).dp),
                                    )
                                }
                            }
                        }
                        PlanWhenLabel(
                            block = s.group.latest,
                            canEdit = canEdit(s.group.latest),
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
        // 꾹 메뉴: 편집 · 내보내기 · 삭제 · 초대 · 설정 (동동, 손을 뗄 때)
        val m = menu
        val ms = m?.let { slots.getOrNull(it) } as? RecordPath.Slot.Item
        if (m != null && ms != null) {
            val d = m - p
            val th = d * step
            val mx = radius * sin(th)
            // 요약·예정/보류 줄이 있으면 메뉴를 더 아래로(2026-11-17).
            val hasSub = RecordSubtitle.listOf(ms.group.latest) != null
            val hasStatus = SHOW_STATUS_IN_ORBIT && PlanStatus.of(ms.group.latest).label.isNotEmpty()
            val below = (if (large) 84.dp else 72.dp) + (if (hasSub) 14.dp else 0.dp) + (if (hasStatus) 16.dp else 0.dp)
            val my = itemY - radius * (1f - cos(th)) + below - lift - bandTop
            Row(
                Modifier
                    .align(Alignment.TopCenter)
                    .offset { IntOffset(mx.roundToPx(), my.roundToPx() + bob.value.roundToInt()) },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (canEdit(ms.group.latest)) ActionDot(GraphIcons.Edit, "편집", Paper.accent, Paper.accentInk) { menu = null; onEdit(ms.group) }
                ActionDot(GraphIcons.Download, "내보내기", Glass.copy(alpha = 0.16f), GraphColors.label) { menu = null; onExport(ms.group) }
                ActionDot(GraphIcons.Trash, "삭제", Glass.copy(alpha = 0.16f), StatusColors.dangerOnDark) { menu = null; onDelete(ms.group) }
                ActionDot(GraphIcons.People, "멤버 초대", Glass.copy(alpha = 0.16f), GraphColors.label) { menu = null; onInvite(ms.group) }
                if (canEdit(ms.group.latest)) ActionDot(GraphIcons.Tune, "자료형", Glass.copy(alpha = 0.16f), GraphColors.label) { menu = null; onSettings(ms.group) }
            }
        }
    }
}

/** 하위 궤도 칸 폭: 타이틀 15자가 들어가게(2026-11-16). */
private val OrbitTitleWidth = 148.dp

private const val OrbitTitleMax = 15

private fun orbitTitle(title: String): String =
    if (title.length <= OrbitTitleMax) title else title.take(OrbitTitleMax)

/**
 * 꾹 중 위(추가) 안내(2026-11-19: 아래 편집 힌트 제거).
 * 화살표+플러스. pill 없음. 손을 떼면 부모에서 지움.
 */
@Composable
private fun SwipeCue(
    up: Boolean,
    hot: Boolean,
    label: String,
    modifier: Modifier = Modifier,
) {
    if (!up) return
    val fg = if (hot) Paper.accentInk else GraphColors.muted.copy(alpha = 0.9f)
    val arrow = if (hot) 36.dp else 30.dp
    val action = if (hot) 28.dp else 24.dp
    Column(
        modifier.fillMaxWidth().semantics { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(GraphIcons.ArrowUp, contentDescription = null, tint = fg, modifier = Modifier.size(arrow))
        Icon(GraphIcons.Plus, contentDescription = null, tint = fg, modifier = Modifier.size(action))
    }
}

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
private fun ActionDot(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, bg: Color, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(32.dp).clip(CircleShape).background(bg).border(1.dp, Glass.copy(alpha = 0.18f), CircleShape)
            .clickable(onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp)) }
}
