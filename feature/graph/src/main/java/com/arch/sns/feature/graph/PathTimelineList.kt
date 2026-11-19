package com.arch.sns.feature.graph

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.graph.PlanStatus
import com.arch.sns.core.domain.graph.RecordPath
import com.arch.sns.core.domain.graph.RecordTimeline

/*
 * 타임라인으로 보기(2026-11-17, 명세 "타임라인으로 보기"). 하위 줄을 세로 시간 줄로.
 * 순서는 궤도·표와 같다(시각으로 다시 늘어놓지 않음). 날짜가 바뀌면 날짜 머리.
 * 왼쪽 시각을 누르면 언제 바꾸기, 줄을 누르면 그 기록으로.
 */

private val TimeW = 46.dp
private val RailW = 26.dp
private val Planned = StatusColors.planned
private val Held = StatusColors.held

@Composable
internal fun PathTimelineList(
    groups: List<RecordPath.Group>,
    onItem: (RecordPath.Group) -> Unit,
    onTime: (String) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
    /** 링크 칩을 누르면 이어진 기록으로. */
    onLink: (String) -> Unit = {},
    /** 끌어 놓은 기록의 새 언제(2026-11-17). */
    onMove: (String, Long) -> Unit = { _, _ -> },
    canEdit: (com.arch.sns.core.domain.graph.GraphBlock) -> Boolean = { false },
    /** 날짜 머리 옆 +: 그 날짜의 언제로 새 기록(2026-11-17). */
    onAddAt: (Long) -> Unit = {},
    /** 줄 오른쪽 `›`: 그 기록 안으로(2026-11-17). 줄 자체를 누르면 [onItem](상세). */
    onEnter: ((RecordPath.Group) -> Unit)? = null,
    /** 하위 기록이 있나(2026-11-18): 없으면 `›`를 보이지 않는다(들어가도 빈 화면이라). */
    hasChildren: (RecordPath.Group) -> Boolean = { true },
    /** 상태(예정·완료·보류) 바꾸기(2026-11-17). */
    onSetStatus: (String, PlanStatus) -> Unit = { _, _ -> },
    /** 최근이 위(처음 화면 역순, 2026-11-17). */
    newestFirst: Boolean = false,
    /** 맨 위 제목줄(2026-11-19). null이면 없음. */
    head: ViewHead? = null,
) {
    val zone = remember { java.time.ZoneId.systemDefault() }
    val lines = remember(groups, newestFirst) { RecordTimeline.lines(groups, zone, newestFirst = newestFirst) }
    // 줄마다 날짜(머리는 그 날짜, 기록은 그 기록의 날짜).
    val dayAt = remember(lines) {
        var cur: java.time.LocalDate? = null
        lines.map { l ->
            when (l) {
                is RecordTimeline.Day -> l.date.also { cur = it }
                is RecordTimeline.Item -> cur ?: java.time.LocalDate.now(zone)
            }
        }
    }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val density = androidx.compose.ui.platform.LocalDensity.current

    // ── 끌기(꾹 눌러 위아래로). 들고 있는 줄은 손가락을 따라 위에 떠 있고, 원래 자리는 흐리게.
    var dragKey by remember { mutableStateOf<String?>(null) }
    var dragTop by remember { mutableStateOf(0f) }
    var dragH by remember { mutableStateOf(0) }
    val dragItem = lines.firstOrNull { it is RecordTimeline.Item && it.group.key == dragKey } as RecordTimeline.Item?
    /** (놓을 날짜, 그날 다른 기록 시각, 끼울 자리) */
    fun target(): Triple<java.time.LocalDate, List<Long>, Int>? {
        val item = dragItem ?: return null
        val center = dragTop + dragH / 2f
        val infos = list.layoutInfo.visibleItemsInfo
        val hit = infos.firstOrNull { center >= it.offset && center < it.offset + it.size } ?: infos.lastOrNull() ?: return null
        val key = hit.key as? String ?: return null
        fun othersOf(day: java.time.LocalDate) = lines.indices.filter { i ->
            val l = lines[i]
            l is RecordTimeline.Item && l.group.key != item.group.key && dayAt[i] == day
        }.map { (lines[it] as RecordTimeline.Item).group.latest.createdAt }.sorted()
        return when {
            key == "next" -> {
                val last = dayAt.lastOrNull() ?: java.time.LocalDate.now(zone)
                Triple(last.plusDays(1), emptyList(), 0)
            }
            key == "add" || key == "pad" -> {
                val day = dayAt.lastOrNull() ?: return null
                val others = othersOf(day)
                Triple(day, others, others.size)
            }
            key.startsWith("d:") -> {
                val day = dayAt[key.removePrefix("d:").toInt()]
                val others = othersOf(day)
                // 역순이면 날짜 머리가 그날 맨 위(최근 쪽) → 맨 끝 자리.
                Triple(day, others, if (newestFirst) others.size else 0)
            }
            else -> {
                val i = lines.indexOfFirst { it is RecordTimeline.Item && "i:${it.group.key}" == key }
                if (i < 0) return null
                val day = dayAt[i]
                val others = othersOf(day)
                val at = (lines[i] as RecordTimeline.Item).group.latest.createdAt
                if (key == "i:${item.group.key}") {
                    // 제자리: 원래 시각 그대로
                    Triple(day, others, others.count { it <= at })
                } else {
                    val before = center < hit.offset + hit.size / 2f
                    val idx = others.indexOf(at).coerceAtLeast(0)
                    // 역순 화면: 위가 더 늦은 시각이므로 before/after를 뒤집어 끼운다.
                    val pos = when {
                        newestFirst && before -> idx + 1
                        newestFirst && !before -> idx
                        before -> idx
                        else -> idx + 1
                    }
                    Triple(day, others, pos)
                }
            }
        }
    }
    val preview: Long? = dragItem?.let { item -> target()?.let { (day, others, pos) -> RecordTimeline.dropTime(others, pos, item.group.latest.createdAt, day, zone) } }
    // 끌기 처리는 처음 만든 때의 값을 잡아 두므로, 놓을 때는 늘 지금 값을 읽는다.
    val nowPreview by androidx.compose.runtime.rememberUpdatedState(preview)
    val nowDrag by androidx.compose.runtime.rememberUpdatedState(dragItem)
    val nowMove by androidx.compose.runtime.rememberUpdatedState(onMove)
    fun label(at: Long, from: Long): String {
        val a = java.time.Instant.ofEpochMilli(at).atZone(zone)
        val f = java.time.Instant.ofEpochMilli(from).atZone(zone)
        val hm = "%02d:%02d".format(a.hour, a.minute)
        return if (a.toLocalDate() == f.toLocalDate()) hm else "${a.monthValue}월 ${a.dayOfMonth}일 $hm"
    }
    // 가장자리에 닿으면 저절로 민다.
    androidx.compose.runtime.LaunchedEffect(dragKey) {
        if (dragKey == null) return@LaunchedEffect
        val edge = with(density) { 64.dp.toPx() }
        val step = with(density) { 9.dp.toPx() }
        while (dragKey != null) {
            androidx.compose.runtime.withFrameNanos { }
            val vp = list.layoutInfo.viewportSize.height
            val c = dragTop + dragH / 2f
            when {
                c < edge -> list.scrollBy(-step)
                c > vp - edge -> list.scrollBy(step)
            }
        }
    }

    // ── 놓은 뒤 알림: `16:00으로 변경 [시각 입력하기]`
    var note by remember { mutableStateOf<Pair<String, String>?>(null) }
    androidx.compose.runtime.LaunchedEffect(note) { if (note != null) { kotlinx.coroutines.delay(4000); note = null } }
    // 언제가 바뀐 줄은 새 자리로 옮겨 가 잠깐 밝게, 화면도 따라간다.
    var flash by remember { mutableStateOf<String?>(null) }
    var lastTimes by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    androidx.compose.runtime.LaunchedEffect(lines) {
        val now = lines.filterIsInstance<RecordTimeline.Item>().associate { it.group.key to it.group.latest.createdAt }
        val moved = now.keys.firstOrNull { k -> lastTimes[k] != null && lastTimes[k] != now[k] }
        lastTimes = now
        if (moved != null) {
            flash = moved
            val i = lines.indexOfFirst { it is RecordTimeline.Item && it.group.key == moved }
            if (i >= 0 && list.layoutInfo.visibleItemsInfo.none { it.index == i && it.offset >= 0 }) list.animateScrollToItem((i - 1).coerceAtLeast(0))
            kotlinx.coroutines.delay(1200)
            flash = null
        }
    }

    // ── 당겨서 기록 추가(2026-11-17): 맨 위/아래에서 당기면 그 날의 맨 앞·맨 끝 시각으로 새 기록.
    // 역순(최근이 위)이면 위=첫 날 맨 끝, 아래=마지막 날 맨 앞.
    val pullMax = with(density) { 72.dp.toPx() }
    // 햅틱(2026-11-18): 꾹 누르기 시작, 끌기 끝, 기준 넘음, 확정에 짧게.
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    var pull by remember { mutableStateOf(0f) }
    fun dayTimes(day: java.time.LocalDate) = lines.indices.filter { j -> lines[j] is RecordTimeline.Item && dayAt[j] == day }
        .map { j -> (lines[j] as RecordTimeline.Item).group.latest.createdAt }.sorted()
    val addTop: () -> Unit = {
        val day = dayAt.firstOrNull()
        if (day == null) onAdd() else dayTimes(day).let { t ->
            onAddAt(RecordTimeline.dropTime(t, if (newestFirst) t.size else 0, System.currentTimeMillis(), day, zone))
        }
    }
    val addBottom: () -> Unit = {
        val day = dayAt.lastOrNull()
        if (day == null) onAdd() else dayTimes(day).let { t ->
            onAddAt(RecordTimeline.dropTime(t, if (newestFirst) 0 else t.size, System.currentTimeMillis(), day, zone))
        }
    }
    val nowTop by androidx.compose.runtime.rememberUpdatedState(addTop)
    val nowBottom by androidx.compose.runtime.rememberUpdatedState(addBottom)
    val nowDragging by androidx.compose.runtime.rememberUpdatedState(dragKey != null)
    val pullConn = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                // 당긴 채로 되돌리면 당김부터 줄인다.
                if (pull > 0f && available.y < 0f) { val d = maxOf(available.y, -pull); pull += d; return androidx.compose.ui.geometry.Offset(0f, d) }
                if (pull < 0f && available.y > 0f) { val d = minOf(available.y, -pull); pull += d; return androidx.compose.ui.geometry.Offset(0f, d) }
                return androidx.compose.ui.geometry.Offset.Zero
            }
            override fun onPostScroll(consumed: androidx.compose.ui.geometry.Offset, available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                if (nowDragging || source != androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput || available.y == 0f) return androidx.compose.ui.geometry.Offset.Zero
                pull = (pull + available.y * 0.5f).coerceIn(-pullMax * 1.5f, pullMax * 1.5f)
                return androidx.compose.ui.geometry.Offset(0f, available.y)
            }
            override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                val p = pull
                if (p == 0f) return androidx.compose.ui.unit.Velocity.Zero
                pull = 0f
                if (p >= pullMax) nowTop() else if (p <= -pullMax) nowBottom()
                return available
            }
        }
    }

    Column(modifier) {
        if (head != null) ViewHeadRow(head, Modifier.align(Alignment.CenterHorizontally).widthIn(max = 640.dp).fillMaxWidth())
    Box(Modifier.weight(1f).fillMaxWidth()) {
        Box(Modifier.align(Alignment.TopCenter).widthIn(max = 640.dp).fillMaxWidth().fillMaxHeight()) {
            LazyColumn(
                Modifier.fillMaxSize().nestedScroll(pullConn),
                state = list,
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                itemsIndexed(lines, key = { i, l -> if (l is RecordTimeline.Item) "i:${l.group.key}" else "d:$i" }) { i, l ->
                    when (l) {
                        is RecordTimeline.Day -> DayHead(
                            l, first = i == 0, modifier = Modifier.animateItem(),
                            // 그날 맨 끝 다음 시각(마지막 + 1시간, 없거나 지금 시각이 더 늦으면 지금 시각을 그날로).
                            onAdd = {
                                val others = lines.indices.filter { j -> lines[j] is RecordTimeline.Item && dayAt[j] == l.date }
                                    .map { j -> (lines[j] as RecordTimeline.Item).group.latest.createdAt }.sorted()
                                onAddAt(RecordTimeline.dropTime(others, others.size, System.currentTimeMillis(), l.date, zone))
                            },
                        )
                        is RecordTimeline.Item -> {
                            // 다음 줄이 같은 날 기록이면 선을 아래로 잇는다.
                            val more = lines.getOrNull(i + 1) is RecordTimeline.Item
                            val key = l.group.key
                            val b = l.group.latest
                            val lit by androidx.compose.animation.core.animateFloatAsState(if (flash == key) 1f else 0f, androidx.compose.animation.core.tween(400), label = "flash")
                            ItemLine(
                                l, more, onItem, onTime, onLink,
                                onStatus = if (canEdit(b)) ({ st -> onSetStatus(b.id, st) }) else null,
                                onEnter = onEnter?.takeIf { hasChildren(l.group) },
                                modifier = Modifier.animateItem()
                                    // 놓은 자리에서 살짝 떠올랐다 내려앉기(2026-11-18): 하늘빛과 함께 2.5% 커졌다 돌아옴.
                                    .graphicsLayer { alpha = if (dragKey == key) 0.25f else 1f; scaleX = 1f + 0.025f * lit; scaleY = 1f + 0.025f * lit }
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Paper.accent.copy(alpha = 0.16f * lit))
                                    .then(
                                        if (!canEdit(b)) Modifier
                                        else Modifier.pointerInput(key) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = {
                                                    val info = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "i:$key" }
                                                    dragTop = info?.offset?.toFloat() ?: 0f
                                                    dragH = info?.size ?: 0
                                                    dragKey = key
                                                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                                },
                                                onDrag = { ch, d -> ch.consume(); dragTop += d.y },
                                                onDragEnd = {
                                                    val at = nowPreview
                                                    val held = nowDrag?.group?.latest
                                                    dragKey = null
                                                    if (held != null && at != null && at != held.createdAt) {
                                                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.GestureEnd)
                                                        nowMove(held.id, at)
                                                        note = held.id to "${label(at, held.createdAt)}으로 변경"
                                                    }
                                                },
                                                onDragCancel = { dragKey = null },
                                            )
                                        },
                                    )
                                    .semantics { if (canEdit(b)) contentDescription = "${b.title}, 꾹 눌러 끌면 언제 옮기기" },
                            )
                        }
                    }
                }
                // 비었을 때(2026-11-17): 오늘 날짜 머리(옆 +)와 흐린 빈 줄, 안내 두 줄.
                if (lines.isEmpty()) {
                    item(key = "empty") {
                        val today = java.time.LocalDate.now(zone)
                        Column {
                            DayHead(
                                RecordTimeline.Day(today, RecordTimeline.dayLabel(today, today), "오늘"), first = true,
                                onAdd = { onAddAt(RecordTimeline.dropTime(emptyList(), 0, System.currentTimeMillis(), today, zone)) },
                            )
                            EmptyLine()
                        }
                    }
                }
                // 끄는 동안만: 맨 아래 `다음 날` 칸(빈 날로 옮기기).
                if (dragKey != null) {
                    item(key = "next") {
                        val day = (dayAt.lastOrNull() ?: java.time.LocalDate.now(zone)).plusDays(1)
                        Box(
                            Modifier.fillMaxWidth().padding(start = TimeW + RailW, top = 14.dp).height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, GraphColors.label.copy(alpha = 0.3f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("다음 날  ${RecordTimeline.dayLabel(day, java.time.LocalDate.now(zone))}", color = GraphColors.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                // 끌 때 맨 아래까지 내려갈 자리.
                item(key = "pad") { Spacer(Modifier.height(if (dragKey != null) 120.dp else 0.dp)) }
            }
            // 당겨서 기록 추가 알림(위·아래).
            if (pull != 0f) {
                val top = pull > 0f
                val ready = kotlin.math.abs(pull) >= pullMax
                // 72dp를 넘어 `놓으면 기록 추가`가 될 때 한 번.
                androidx.compose.runtime.LaunchedEffect(ready) { if (ready) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.GestureThresholdActivate) }
                Row(
                    Modifier.align(if (top) Alignment.TopCenter else Alignment.BottomCenter)
                        .offset { androidx.compose.ui.unit.IntOffset(0, ((if (top) pull else pull) * 0.6f).toInt()) }
                        .graphicsLayer { alpha = (kotlin.math.abs(pull) / pullMax).coerceIn(0f, 1f) }
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (ready) Paper.accent else GraphColors.label.copy(alpha = 0.14f))
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Icon(GraphIcons.Plus, contentDescription = null, tint = if (ready) Paper.accentInk else GraphColors.label, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (ready) "놓으면 기록 추가" else "당겨서 기록 추가",
                        color = if (ready) Paper.accentInk else GraphColors.label,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            // 들고 있는 줄: 손가락을 따라, 바뀔 언제를 시각 자리에(`→ 16:00`).
            if (dragItem != null) {
                val from = dragItem.group.latest.createdAt
                ItemLine(
                    dragItem, more = false, onItem = {}, onTime = {}, onLink = {},
                    // 바뀔 시각을 하늘색으로(날짜가 바뀌면 놓은 날짜 묶음 위라 보인다).
                    timeText = preview?.takeIf { it != from }?.let { java.time.Instant.ofEpochMilli(it).atZone(zone).let { t -> "%02d:%02d".format(t.hour, t.minute) } },
                    modifier = Modifier
                        .offset { androidx.compose.ui.unit.IntOffset(0, dragTop.toInt()) }
                        .zIndex(3f)
                        .shadow(10.dp, RoundedCornerShape(12.dp))
                        .clip(RoundedCornerShape(12.dp))
                        .background(GraphColors.canvas.copy(alpha = 0.96f))
                        .border(1.dp, Paper.accent.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
                )
            }
            note?.let { (id, text) ->
                Row(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)
                        .shadow(8.dp, RoundedCornerShape(999.dp))
                        .clip(RoundedCornerShape(999.dp))
                        .background(Paper.ink)
                        .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text, color = Paper.white, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "시각 입력하기",
                        color = Paper.ink,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(Paper.accent)
                            .clickable { note = null; onTime(id) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
    }
}

/** 날짜 머리: 굵은 날짜, `오늘`·`내일`·`어제`는 하늘색 pill, 오른쪽으로 가는 선. */
@Composable
private fun DayHead(d: RecordTimeline.Day, first: Boolean, modifier: Modifier = Modifier, onAdd: (() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(top = if (first) 4.dp else 22.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(d.label, color = GraphColors.label, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        if (d.rel != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                d.rel!!,
                color = Paper.accentInk,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(Paper.accent).padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        if (onAdd != null) {
            Spacer(Modifier.width(6.dp))
            // 날짜 옆 +(2026-11-17): 그 날짜로 새 기록. 누르면 살짝 작아짐(2026-11-18).
            val src = remember { MutableInteractionSource() }
            // 주요 버튼(2026-11-18): `오늘` 날짜의 +만 하늘색으로 채움, 다른 날은 테두리만.
            val main = d.rel == "오늘"
            Box(
                Modifier.pressScale(src).size(26.dp).clip(CircleShape)
                    .then(if (main) Modifier.background(Paper.accent) else Modifier.border(1.dp, GraphColors.label.copy(alpha = 0.35f), CircleShape))
                    .pressClick(src, onClick = onAdd)
                    .semantics { contentDescription = "${d.label}에 기록 추가" },
                contentAlignment = Alignment.Center,
            ) { androidx.compose.material3.Icon(GraphIcons.Plus, contentDescription = null, tint = if (main) Paper.accentInk else GraphColors.label, modifier = Modifier.size(15.dp)) }
        }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f).height(1.dp).background(GraphColors.label.copy(alpha = 0.18f)))
    }
}

/** 기록 한 줄: 시각 | 선과 점(분류 색. 완료 채움, 예정 고리, 보류 흐림) | 타이틀·상태, 요약(있으면). 분류 글자는 두지 않는다. */
@Composable
private fun ItemLine(
    e: RecordTimeline.Item,
    more: Boolean,
    onItem: (RecordPath.Group) -> Unit,
    onTime: (String) -> Unit,
    onLink: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** 끄는 동안 시각 자리에 보일 글자(`→ 16:00`). */
    timeText: String? = null,
    /** 있으면 상태 pill을 눌러 바꾼다. */
    onStatus: ((PlanStatus) -> Unit)? = null,
    /** 있으면 오른쪽 `›`: 그 기록 안으로. */
    onEnter: ((RecordPath.Group) -> Unit)? = null,
) {
    val b = e.group.latest
    val c = GraphColors.keyword(b.keyword)
    val line = GraphColors.label.copy(alpha = 0.22f)
    // 높이를 가장 큰 칸에 맞춰 선이 줄 아래까지 이어지게.
    Row(modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
        Text(
            timeText ?: e.time,
            color = if (timeText != null) Paper.accent else GraphColors.label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.width(TimeW).padding(top = 2.dp)
                .clip(RoundedCornerShape(6.dp)).clickable { onTime(b.id) }
                .padding(vertical = 2.dp)
                .semantics { contentDescription = "${e.time}, 언제 바꾸기" },
        )
        Box(
            Modifier.width(RailW).fillMaxHeight().drawBehind {
                val x = size.width / 2
                val dotY = 11.dp.toPx()
                if (more) drawLine(line, Offset(x, dotY), Offset(x, size.height), strokeWidth = 1.5.dp.toPx())
            },
            contentAlignment = Alignment.TopCenter,
        ) {
            val dot = Modifier.padding(top = 5.dp).size(12.dp).clip(CircleShape)
            when (e.status) {
                PlanStatus.Planned -> Box(dot.background(GraphColors.canvas).border(2.dp, c, CircleShape))
                PlanStatus.Held -> Box(dot.background(c.copy(alpha = 0.35f)))
                PlanStatus.Done -> Box(dot.background(c))
            }
        }
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { onItem(e.group) }
                .padding(start = 6.dp, end = 6.dp, top = 2.dp, bottom = 16.dp)
                .semantics { contentDescription = "${b.title} 자세히" },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    b.title,
                    color = GraphColors.label.copy(alpha = if (e.status == PlanStatus.Held) 0.55f else 1f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                StatusPill(e.status, onStatus)
            }
            if (e.summary != null) {
                Text(e.summary!!, color = GraphColors.muted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
            }
            // 항목 한 줄(2026-11-17): 적은 순서대로 흐린 이름과 값, 넘치면 `…`. 어떤 분류든 같다.
            if (e.fields.isNotEmpty()) {
                val line = remember(e.fields) {
                    androidx.compose.ui.text.buildAnnotatedString {
                        e.fields.forEachIndexed { i, (k, v) ->
                            if (i > 0) append("   ")
                            withStyle(androidx.compose.ui.text.SpanStyle(color = GraphColors.muted)) { append(k) }
                            append(" ")
                            withStyle(androidx.compose.ui.text.SpanStyle(color = GraphColors.label, fontWeight = FontWeight.SemiBold)) { append(v) }
                        }
                    }
                }
                Text(line, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            }
            // 건 링크만(2026-11-17): 받은 링크 없음. 고리 기호는 제목 옆에만.
            if (e.links.isNotEmpty()) {
                LinkChipRow(e.links.map { it.first to it.second }, onLink = onLink)
            }
        }
        // 들어가기(2026-11-17): 줄을 누르면 상세(기록 시트), 오른쪽 `›`를 누르면 그 기록 안(그 기록의 타임라인)으로.
        if (onEnter != null) {
            Box(
                Modifier.size(width = 36.dp, height = 40.dp).clip(RoundedCornerShape(12.dp)).clickable { onEnter(e.group) }
                    .semantics { contentDescription = "${b.title} 안으로" },
                contentAlignment = Alignment.Center,
            ) { Text("›", color = GraphColors.muted, fontSize = 22.sp) }
        } else {
            // 하위 기록이 없으면 `›` 없이 자리만(줄마다 오른쪽 끝을 맞춤).
            Spacer(Modifier.width(36.dp))
        }
    }
}

private val DoneGreen = StatusColors.done

private fun statusName(s: PlanStatus) = when (s) {
    PlanStatus.Planned -> "예정"
    PlanStatus.Held -> "보류"
    PlanStatus.Done -> "완료"
}

private fun statusColor(s: PlanStatus) = when (s) {
    PlanStatus.Planned -> Planned
    PlanStatus.Held -> Held
    PlanStatus.Done -> DoneGreen
}

/** 타임라인 상태 pill(2026-11-17): 예정(노랑)·완료(초록)·보류(빨강) 테두리 pill. 내 기록이면 눌러 고르기. */
@Composable
private fun StatusPill(s: PlanStatus, onStatus: ((PlanStatus) -> Unit)?) {
    var open by remember { mutableStateOf(false) }
    val c = statusColor(s)
    val src = remember { MutableInteractionSource() }
    Box {
        Text(
            statusName(s) + if (onStatus != null) " ▾" else "",
            color = c,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.pressScale(src).clip(RoundedCornerShape(999.dp)).border(1.dp, c.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                .then(if (onStatus != null) Modifier.pressClick(src) { open = true } else Modifier)
                .padding(horizontal = 7.dp, vertical = 2.dp)
                .semantics { contentDescription = "상태 ${statusName(s)}" + if (onStatus != null) ", 바꾸기" else "" },
        )
        if (onStatus != null) {
            androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = Paper.white) {
                listOf(PlanStatus.Planned, PlanStatus.Done, PlanStatus.Held).forEach { k ->
                    androidx.compose.material3.DropdownMenuItem(
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(statusColor(k)))
                                Spacer(Modifier.width(8.dp))
                                Text(statusName(k), color = Paper.ink, fontSize = 13.sp, fontWeight = if (k == s) FontWeight.Bold else FontWeight.Normal)
                                if (k == s) Text("  ✓", color = Paper.accentInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        },
                        onClick = { open = false; if (k != s) onStatus(k) },
                    )
                }
            }
        }
    }
}

/** 타임라인 링크 칩 한 줄: 고리 기호 + 타이틀(이름 라벨·받은 링크 없음, 2026-11-17). 두 개까지, 나머지 `+N`. */
@Composable
private fun LinkChipRow(items: List<Pair<String, String?>>, onLink: (String) -> Unit) {
    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        items.take(2).forEach { (title, id) ->
            val tint = if (id == null) GraphColors.muted else Paper.accent
            Row(
                Modifier.widthIn(max = 150.dp).clip(RoundedCornerShape(999.dp))
                    .border(1.dp, tint.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                    .then(if (id != null) Modifier.clickable { onLink(id) } else Modifier)
                    .padding(start = 7.dp, end = 9.dp, top = 3.dp, bottom = 3.dp)
                    .semantics { contentDescription = "링크 $title" + if (id != null) ", 기록으로" else "" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.Icon(GraphIcons.Link, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text(title, color = tint, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (items.size > 2) Text("+${items.size - 2}", color = GraphColors.muted, fontSize = 11.5.sp)
    }
}

/** 빈 타임라인 자리(2026-11-17): 흐린 점선과 빈 점, `아직 기록이 없어요`와 더하는 방법. */
@Composable
private fun EmptyLine() {
    val line = GraphColors.label.copy(alpha = 0.22f)
    Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
        Spacer(Modifier.width(TimeW))
        Box(
            Modifier.width(RailW).fillMaxHeight().drawBehind {
                val x = size.width / 2
                drawLine(line, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.5.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
            },
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(Modifier.padding(top = 5.dp).size(12.dp).clip(CircleShape).background(GraphColors.canvas).border(1.5.dp, line, CircleShape))
        }
        Column(Modifier.weight(1f).padding(start = 6.dp, top = 2.dp, bottom = 28.dp)) {
            Text("아직 기록이 없어요", color = GraphColors.label.copy(alpha = 0.8f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text("날짜 옆 +를 누르거나 위아래로 당겨 추가해요", color = GraphColors.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/**
 * 타임라인·장소 보기 머리(2026-11-19): 지금 어떤 기록을 보는지. 기록 안이면 [block]의 분류 색 점과 `@분류`,
 * 세리프 타이틀, 그 아래 흐린 [sub](`하위 기록 8개`, `장소 6곳`). 처음 화면은 [title]만(`모든 기록`).
 */
internal data class ViewHead(val block: com.arch.sns.core.domain.graph.GraphBlock?, val title: String, val sub: String)

@Composable
internal fun ViewHeadRow(h: ViewHead, modifier: Modifier = Modifier) {
    val kc = h.block?.let { GraphColors.keyword(it.keyword) }
    Row(modifier.padding(start = 4.dp, end = 4.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        // 분류 색 막대: 기록 안이면 그 분류 색, 처음 화면은 별빛.
        Box(Modifier.width(3.dp).height(34.dp).clip(RoundedCornerShape(2.dp)).background(kc ?: GraphColors.label.copy(alpha = 0.5f)))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (h.block != null) {
                    Text(
                        "@${h.block.keyword}", color = com.arch.sns.core.designsystem.ArchPaper.onKeyword, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(kc!!).padding(horizontal = 7.dp, vertical = 1.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    h.title, color = GraphColors.label, fontSize = 17.sp, fontFamily = com.arch.sns.core.designsystem.SerifFamily, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
            Text(h.sub, color = GraphColors.muted, fontSize = 11.5.sp, maxLines = 1)
        }
    }
}
