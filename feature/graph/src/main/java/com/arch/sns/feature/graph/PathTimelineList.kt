package com.arch.sns.feature.graph

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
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
import kotlinx.coroutines.launch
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
import com.arch.sns.core.domain.graph.ReorderDrop
import kotlin.math.roundToInt
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.PlanStatus
import com.arch.sns.core.domain.graph.RecordPath
import com.arch.sns.core.domain.graph.RecordTimeline

/*
 * 타임라인으로 보기(2026-11-17, 명세 "타임라인으로 보기"). 잎만 세로 시간 줄로(2026-11-23).
 * 언제 순·날짜 머리. 왼쪽 시각 → 언제 바꾸기, 줄 → 잎 상세.
 */

private val TimeW = 46.dp
/** 시간 글자와 점·사진 칸(2026-11-19 26→36): 원형 사진 26dp 양옆 5dp. 점(12dp)은 양옆 12dp. */
private val RailW = 36.dp
private val Planned = StatusColors.planned
private val Held = StatusColors.held

@Composable
internal fun PathTimelineList(
    slots: List<RecordTimeline.Slot>,
    graph: ConnectionGraph,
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
    /** 있으면 날짜 옆 +가 `새 기록`·`붙여넣기`를 묻는다(2026-11-30). */
    onPasteAt: ((Long) -> Unit)? = null,
    /** 줄 오른쪽 `›`: [Item.enter] 안으로. 줄 자체를 누르면 [onItem](잎 상세). */
    onEnter: ((RecordPath.Group) -> Unit)? = null,
    /** 하위에 더 있나(잎이면 없음 → `›` 숨김). */
    hasChildren: (RecordPath.Group) -> Boolean = { true },
    /** 상태(예정·완료·보류) 바꾸기(2026-11-17). */
    onSetStatus: (String, PlanStatus) -> Unit = { _, _ -> },
    /** 최근이 위(역순). */
    newestFirst: Boolean = true,
    /** 정렬 바꾸기(최근 ↔ 오래된, 2026-11-23). */
    onNewestFirst: (Boolean) -> Unit = {},
    /** 맨 위 제목줄(2026-11-19). null이면 없음. */
    head: ViewHead? = null,
    /** 경로 줄 기준(지금 보고 있는 기록, 2026-11-23). */
    within: GraphBlock? = null,
    /** 달력에서 넘어올 때 그 날짜 머리로 스크롤(2026-11-23). */
    scrollToDay: java.time.LocalDate? = null,
    onScrollToDayDone: () -> Unit = {},
) {
    val zone = remember { java.time.ZoneId.systemDefault() }
    val lines = remember(slots, newestFirst, graph, within?.id) {
        RecordTimeline.lines(slots, zone, newestFirst = newestFirst, graph = graph, within = within)
    }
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
    // 다이어리 목차 쪽(2026-11-30): 기록 안이면 맨 위에 표제 한 칸(목록 번호가 하나 밀린다).
    val toc = tocTimeline()
    val lead = if (toc && within != null) 1 else 0
    // 다음 일정(2026-11-30): 분마다 시각을 새로 하고, 지금 뒤 가장 이른 기록(보류 빼고)에 표시.
    var nowMs by remember { androidx.compose.runtime.mutableLongStateOf(System.currentTimeMillis()) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(60_000 - System.currentTimeMillis() % 60_000)
            nowMs = System.currentTimeMillis()
        }
    }
    val nextAt = remember(lines, nowMs / 60_000) { RecordTimeline.nextIndex(lines, nowMs) }
    val nextItem = lines.getOrNull(nextAt) as? RecordTimeline.Item
    /** 줄 번호 → 목록 칸 번호(표제 칸만큼 밀림). */
    fun slotOf(i: Int) = i + lead
    // 달력 → 타임라인: 해당 날짜 머리로만 스크롤(없으면 이동 안 함 — 달력에서 이미 막음, 2026-11-23).
    androidx.compose.runtime.LaunchedEffect(scrollToDay, lines) {
        val day = scrollToDay ?: return@LaunchedEffect
        val i = lines.indexOfFirst { it is RecordTimeline.Day && it.date == day }
        if (i >= 0) {
            if (list.layoutInfo.totalItemsCount == 0) kotlinx.coroutines.yield()
            list.animateScrollToItem(slotOf(i))
        }
        onScrollToDayDone()
    }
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
        // 네모 안에 넣지 않아도 됨(2026-11-23): 보이는 줄 중 중심에 가장 가까운 칸(ReorderDrop.nearestIndex).
        val infos = list.layoutInfo.visibleItemsInfo.filter { info ->
            val k = info.key as? String ?: return@filter false
            k == "next" || k == "pad" || k.startsWith("d:") || k.startsWith("i:")
        }
        if (infos.isEmpty()) return null
        val starts = FloatArray(infos.size) { infos[it].offset.toFloat() }
        val ends = FloatArray(infos.size) { (infos[it].offset + infos[it].size).toFloat() }
        val hi = ReorderDrop.nearestIndex(center, starts, ends)
        if (hi < 0) return null
        val hit = infos[hi]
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
            key == "pad" -> {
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
                    val before = ReorderDrop.insertBefore(center, hit.offset.toFloat(), (hit.offset + hit.size).toFloat())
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
    // 자리 비움(2026-11-23): 끈 줄 → 가장 가까운 줄. 사이 칸이 밀려 빈자리가 보인다.
    val dragFromLine = dragKey?.let { k -> lines.indexOfFirst { it is RecordTimeline.Item && it.group.key == k } } ?: -1
    val dragToLine: Int = run {
        if (dragItem == null) return@run -1
        val center = dragTop + dragH / 2f
        val infos = list.layoutInfo.visibleItemsInfo
        val lineInfos = infos.mapNotNull { info ->
            val key = info.key as? String ?: return@mapNotNull null
            val li = when {
                key.startsWith("i:") -> lines.indexOfFirst { it is RecordTimeline.Item && "i:${it.group.key}" == key }
                key.startsWith("d:") -> key.removePrefix("d:").toIntOrNull() ?: -1
                else -> -1
            }
            if (li < 0) null else Triple(li, info.offset.toFloat(), (info.offset + info.size).toFloat())
        }
        if (lineInfos.isEmpty()) return@run -1
        val starts = FloatArray(lineInfos.size) { lineInfos[it].second }
        val ends = FloatArray(lineInfos.size) { lineInfos[it].third }
        val hi = ReorderDrop.nearestIndex(center, starts, ends)
        if (hi < 0) return@run -1
        val (li, a, b) = lineInfos[hi]
        val before = ReorderDrop.insertBefore(center, a, b)
        when {
            before -> li
            else -> (li + 1).coerceAtMost(lines.size)
        }
    }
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
            if (i >= 0 && list.layoutInfo.visibleItemsInfo.none { it.index == slotOf(i) && it.offset >= 0 }) list.animateScrollToItem((slotOf(i) - 1).coerceAtLeast(0))
            kotlinx.coroutines.delay(1200)
            flash = null
        }
    }

    // ── 당겨서 기록 추가(2026-11-17): 맨 위/아래에서 당기면 그 날의 맨 앞·맨 끝 시각으로 새 기록.
    // 역순(최근이 위)이면 위=첫 날 맨 끝, 아래=마지막 날 맨 앞.
    // 2026-11-23: 임계 72→120→100dp, 저항 0.5→0.32 — 살짝 스크롤해도 추가 창이 안 뜨게.
    val pullMax = with(density) { 100.dp.toPx() }
    val pullDamp = 0.32f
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
    val pullConn = remember(pullMax) {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                // 당긴 채로 되돌리면 당김부터 줄인다.
                if (pull > 0f && available.y < 0f) { val d = maxOf(available.y, -pull); pull += d; return androidx.compose.ui.geometry.Offset(0f, d) }
                if (pull < 0f && available.y > 0f) { val d = minOf(available.y, -pull); pull += d; return androidx.compose.ui.geometry.Offset(0f, d) }
                return androidx.compose.ui.geometry.Offset.Zero
            }
            override fun onPostScroll(consumed: androidx.compose.ui.geometry.Offset, available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                if (nowDragging || source != androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput || available.y == 0f) return androidx.compose.ui.geometry.Offset.Zero
                pull = (pull + available.y * pullDamp).coerceIn(-pullMax * 1.5f, pullMax * 1.5f)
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

    val skin = com.arch.sns.core.designsystem.LocalArchSkin.current
    Column(
        modifier.then(
            if (skin.dottedPaper) Modifier.dottedPaperBackdrop(GraphColors.label.copy(alpha = 0.06f))
            else Modifier,
        ),
    ) {
        Row(
            Modifier.align(Alignment.CenterHorizontally).widthIn(max = 640.dp).fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (head != null && lead == 0) {
                // 한 줄(2026-11-24): 왼쪽 `@분류` 알약과 타이틀, 오른쪽 정렬 토글과 같은 줄·같은 높이.
                ViewHeadRow(head, Modifier.weight(1f), compact = true)
            } else {
                Spacer(Modifier.weight(1f))
            }
            // 정렬 뒤집기는 맨 위 날짜 머리 옆으로 옮김(2026-11-30).
        }
    Box(Modifier.weight(1f).fillMaxWidth()) {
        Box(Modifier.align(Alignment.TopCenter).widthIn(max = 640.dp).fillMaxWidth().fillMaxHeight()) {
            LazyColumn(
                Modifier.fillMaxSize().nestedScroll(pullConn),
                state = list,
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                if (lead == 1 && within != null) item(key = "cover") { TocCover(within, lines) }
                lines.forEachIndexed { i, l ->
                item(key = if (l is RecordTimeline.Item) "i:${l.group.key}" else "d:$i") {
                    val gapTarget = if (dragFromLine >= 0 && dragToLine >= 0) {
                        ReorderDrop.gapSlots(dragFromLine, dragToLine.coerceAtMost(lines.lastIndex), i).toFloat()
                    } else 0f
                    val gap by animateFloatAsState(
                        gapTarget,
                        spring(stiffness = Spring.StiffnessMediumLow),
                        label = "tlGap$i",
                    )
                    val vacate = Modifier.offset {
                        IntOffset(0, (gap * (if (dragH > 0) dragH else 56) * 0.92f).roundToInt())
                    }
                    when (l) {
                        is RecordTimeline.Day -> {
                            // 그날 맨 끝 시각(이웃이 있으면 그 시각, 없거나 지금이 더 늦으면 지금을 그날로).
                            fun atEnd(): Long {
                                val others = lines.indices.filter { j -> lines[j] is RecordTimeline.Item && dayAt[j] == l.date }
                                    .map { j -> (lines[j] as RecordTimeline.Item).group.latest.createdAt }.sorted()
                                return RecordTimeline.dropTime(others, others.size, System.currentTimeMillis(), l.date, zone)
                            }
                            DayHead(
                                l, first = i == 0, modifier = Modifier.animateItem().then(vacate),
                                onAdd = { onAddAt(atEnd()) },
                                onPaste = onPasteAt?.let { p -> { p(atEnd()) } },
                                // 맨 위 날짜 옆 뒤집기(2026-11-30): 누르면 최신 ↔ 오래된 순서가 바뀐다. 날이 둘 이상일 때만.
                                flip = if (i == 0 && lines.count { it is RecordTimeline.Day } > 1) Flip(newestFirst) { onNewestFirst(!newestFirst) } else null,
                            )
                        }
                        is RecordTimeline.Item -> {
                            // 다음 줄이 같은 날 기록이면 선을 아래로 잇는다.
                            val more = lines.getOrNull(i + 1) is RecordTimeline.Item
                            val key = l.group.key
                            val b = l.group.latest
                            val lit by androidx.compose.animation.core.animateFloatAsState(if (flash == key) 1f else 0f, androidx.compose.animation.core.tween(400), label = "flash")
                            // 끼울 자리 표시(2026-11-23): 빈자리 위 하늘색 줄.
                            if (dragKey != null && dragToLine == i && dragFromLine != i) {
                                Box(
                                    Modifier.fillMaxWidth().padding(start = TimeW + RailW, end = 12.dp, top = 2.dp, bottom = 2.dp)
                                        .height(3.dp).clip(RoundedCornerShape(999.dp)).background(Paper.accent),
                                )
                            }
                            ItemLine(
                                l, more, onItem, onTime, onLink,
                                next = i == nextAt,
                                onStatus = if (canEdit(b)) ({ st -> onSetStatus(b.id, st) }) else null,
                                // 잎은 하위 없어 `›` 없음. hasChildren으로 감춤.
                                onEnter = onEnter?.takeIf { hasChildren(l.enter) },
                                modifier = Modifier.animateItem().then(vacate)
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
                // 100dp를 넘어 `놓으면 기록 추가`가 될 때 한 번.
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
            // 다음 일정으로(2026-11-30): 표시한 줄이 화면 밖이면 아래 오른쪽 카드 알약. 무엇인지(시각·타이틀)와 방향.
            if (nextItem != null && dragKey == null) {
                val nextKey = "i:${nextItem.group.key}"
                val nextSlot = slotOf(nextAt)
                val vis by remember(nextKey, nextSlot) {
                    androidx.compose.runtime.derivedStateOf {
                        val info = list.layoutInfo.visibleItemsInfo
                        when {
                            info.any { it.key == nextKey } -> 0
                            (info.firstOrNull()?.index ?: 0) > nextSlot -> -1
                            else -> 1
                        }
                    }
                }
                if (vis != 0) {
                    NextScheduleButton(
                        nextItem, nowMs, up = vis < 0,
                        onClick = { scope.launch { list.animateScrollToItem(nextSlot, -(list.layoutInfo.viewportSize.height / 3)) } },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = if (note != null) 64.dp else 12.dp),
                    )
                }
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
private fun DayHead(d: RecordTimeline.Day, first: Boolean, modifier: Modifier = Modifier, onAdd: (() -> Unit)? = null, onPaste: (() -> Unit)? = null, flip: Flip? = null) {
    // 붙여넣을 기록이 있으면 +가 `새 기록`·`붙여넣기`를 묻는다(2026-11-30).
    val add: (() -> Unit)? = if (onAdd != null && onPaste != null) ({ addMenuFor = d.date }) else onAdd
    AddMenu(d.date, onAdd, onPaste)
    if (tocTimeline()) { TocDayHead(d, first, modifier, add, flip); return }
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
        if (add != null) {
            Spacer(Modifier.width(6.dp))
            // 날짜 옆 +(2026-11-17): 그 날짜로 새 기록. 누르면 살짝 작아짐(2026-11-18).
            val src = remember { MutableInteractionSource() }
            // 주요 버튼(2026-11-18): `오늘` 날짜의 +만 하늘색으로 채움, 다른 날은 테두리만.
            val main = d.rel == "오늘"
            Box(
                Modifier.pressScale(src).size(26.dp).clip(CircleShape)
                    .then(if (main) Modifier.background(Paper.accent) else Modifier.border(1.dp, GraphColors.label.copy(alpha = 0.35f), CircleShape))
                    .pressClick(src, onClick = add!!)
                    .semantics { contentDescription = "${d.label}에 기록 추가" + if (onPaste != null) " 또는 붙여넣기" else "" },
                contentAlignment = Alignment.Center,
            ) { androidx.compose.material3.Icon(GraphIcons.Plus, contentDescription = null, tint = if (main) Paper.accentInk else GraphColors.label, modifier = Modifier.size(15.dp)) }
        }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f).height(1.dp).background(GraphColors.label.copy(alpha = 0.18f)))
        if (flip != null) { Spacer(Modifier.width(8.dp)); FlipChip(flip) }
    }
}

/** 기록 한 줄: 시각 | 선과 점(또는 도장·폴라로이드) | 타이틀·상태, 요약. 스킨 슬롯으로 겉만(2026-11-23). */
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
    /** 다음 일정이면 타이틀 옆 `다음 일정`(2026-11-30). */
    next: Boolean = false,
) {
    // 다이어리 목차 쪽(2026-11-30, 시안 D4).
    if (tocTimeline()) { TocLine(e, onItem, onTime, modifier, timeText, onStatus, onEnter, next); return }
    val skin = com.arch.sns.core.designsystem.LocalArchSkin.current
    val b = e.group.latest
    val c = GraphColors.keyword(b.keyword)
    val line = GraphColors.label.copy(alpha = 0.22f)
    val stamp = skin.dayMark == com.arch.sns.core.designsystem.DayMarkSlot.Stamp
    val polaroid = skin.cover == com.arch.sns.core.designsystem.CoverSlot.Polaroid
    val hand = skin.handValues || skin.fieldValue == com.arch.sns.core.designsystem.FieldValueSlot.Hand
    // 높이를 가장 큰 칸에 맞춰 선이 줄 아래까지 이어지게.
    Row(modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
        Text(
            timeText ?: e.time,
            color = if (timeText != null) Paper.accent else GraphColors.label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = if (stamp) skin.titleFamily else null,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.width(TimeW).padding(top = 2.dp)
                .clip(RoundedCornerShape(6.dp)).clickable { onTime(b.id) }
                .padding(vertical = 2.dp)
                .semantics { contentDescription = "${e.time}, 언제 바꾸기" },
        )
        // 사진이 있으면 점 대신 작은 원형(또는 폴라로이드) 사진, 누르면 크게 보기(2026-11-19).
        val cover = b.cover
        var viewer by remember(b.id) { mutableStateOf(false) }
        Box(
            Modifier.width(RailW).fillMaxHeight().drawBehind {
                val x = size.width / 2
                val dotY = (if (cover != null) 26.dp else 11.dp).toPx()
                if (more) drawLine(line, Offset(x, dotY), Offset(x, size.height), strokeWidth = 1.5.dp.toPx())
            },
            contentAlignment = Alignment.TopCenter,
        ) {
            if (cover != null) {
                if (polaroid) {
                    Box(
                        Modifier
                            .padding(top = 2.dp)
                            .clickable { viewer = true }
                            .semantics { contentDescription = "${b.title} 사진 크게 보기" },
                    ) {
                        CalendarCoverThumb(
                            cover = cover,
                            skin = skin,
                            modifier = Modifier
                                .size(width = 28.dp, height = 32.dp)
                                .graphicsLayer { alpha = if (e.status == PlanStatus.Held) 0.6f else 1f },
                        )
                    }
                } else {
                    val ring = when (e.status) {
                        PlanStatus.Planned -> Modifier.border(2.dp, c, CircleShape)
                        PlanStatus.Held -> Modifier.border(1.5.dp, c.copy(alpha = 0.45f), CircleShape)
                        PlanStatus.Done -> Modifier.border(1.5.dp, c, CircleShape)
                    }
                    Box(
                        Modifier.size(26.dp).clip(CircleShape).then(ring)
                            .clickable { viewer = true }
                            .semantics { contentDescription = "${b.title} 사진 크게 보기" },
                    ) {
                        com.arch.sns.core.ui.RemoteImage(
                            if (cover.startsWith("users/")) com.arch.sns.core.domain.graph.GraphWire.thumbOf(cover) else cover,
                            Modifier.matchParentSize().graphicsLayer { alpha = if (e.status == PlanStatus.Held) 0.6f else 1f },
                            contentDescription = null,
                        )
                    }
                }
            } else if (stamp) {
                val done = e.status == PlanStatus.Done
                Box(
                    Modifier
                        .padding(top = 2.dp)
                        .size(16.dp)
                        .graphicsLayer { rotationZ = stampTilt(b.id); alpha = if (e.status == PlanStatus.Held) 0.5f else 1f }
                        .clip(CircleShape)
                        .then(
                            if (done) Modifier.background(c.copy(alpha = 0.92f))
                            else Modifier.background(c.copy(alpha = 0.12f)).border(1.5.dp, c, CircleShape),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stampLabel(b.title),
                        color = if (done) com.arch.sns.core.designsystem.ArchPaper.onKeyword else c,
                        fontSize = 7.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = skin.handFamily,
                        maxLines = 1,
                    )
                }
            } else {
                val dot = Modifier.padding(top = 5.dp).size(12.dp).clip(CircleShape)
                when (e.status) {
                    PlanStatus.Planned -> Box(dot.background(GraphColors.canvas).border(2.dp, c, CircleShape))
                    PlanStatus.Held -> Box(dot.background(c.copy(alpha = 0.35f)))
                    PlanStatus.Done -> Box(dot.background(c))
                }
            }
        }
        if (viewer) PhotoViewer(b.photos, title = b.title) { viewer = false }
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { onItem(e.group) }
                .padding(start = 6.dp, end = 6.dp, top = 2.dp, bottom = 16.dp)
                .semantics { contentDescription = "${b.title} 자세히" },
        ) {
            // 지금 화면~잎 윗부모 경로, 그다음 잎 타이틀·항목(2026-11-22·23).
            if (e.underPath != null) {
                Text(
                    e.underPath!!,
                    color = GraphColors.muted,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    softWrap = false,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = if (e.underPath != null) Modifier.padding(top = 2.dp) else Modifier,
            ) {
                Text(
                    b.title,
                    color = GraphColors.label.copy(alpha = if (e.status == PlanStatus.Held) 0.55f else 1f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = if (stamp) skin.titleFamily else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                StatusPill(e.status, onStatus)
                if (next) NextTag()
            }
            // 기간 끝(2026-11-30): `~ 11월 15일 11:00`.
            if (e.until != null) {
                Text(e.until!!, color = GraphColors.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
            }
            if (e.summary != null) {
                Text(
                    e.summary!!,
                    color = GraphColors.muted,
                    fontSize = 13.sp,
                    fontFamily = if (hand) skin.handFamily else null,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            // 항목 한 줄(2026-11-17): 적은 순서대로 흐린 이름과 값, 넘치면 `…`. 어떤 분류든 같다.
            // (2026-11-20) 체크는 네/아니요 대신 체크 상자, URL은 이름 + 주소 대신 호스트 아이콘(누르면 묻고 열기).
            if (e.fields.isNotEmpty()) {
                var askUrl by remember(b.id) { mutableStateOf<String?>(null) }
                val byKey = remember(b.wire) { b.wire.associateBy { (it["key"] as? String).orEmpty().trim() } }
                val inline = HashMap<String, androidx.compose.foundation.text.InlineTextContent>()
                fun box(id: String, w: Int, content: @Composable () -> Unit) {
                    inline[id] = androidx.compose.foundation.text.InlineTextContent(
                        androidx.compose.ui.text.Placeholder(w.sp, 16.sp, androidx.compose.ui.text.PlaceholderVerticalAlign.TextCenter),
                    ) { content() }
                }
                // 리스트 알약(2026-11-30): 글자 폭을 재서 자리를 잡는다(알약 안쪽 여백 7dp씩).
                val measurer = androidx.compose.ui.text.rememberTextMeasurer()
                val dens = androidx.compose.ui.platform.LocalDensity.current
                val pillStyle = androidx.compose.ui.text.TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, fontFamily = if (hand) skin.handFamily else null)
                fun pillBox(id: String, text: String) {
                    val px = measurer.measure(text, pillStyle, maxLines = 1).size.width + with(dens) { 14.dp.toPx() }
                    val w = with(dens) { px.toSp() }
                    inline[id] = androidx.compose.foundation.text.InlineTextContent(
                        androidx.compose.ui.text.Placeholder(w, 18.sp, androidx.compose.ui.text.PlaceholderVerticalAlign.TextCenter),
                    ) {
                        Box(
                            Modifier.fillMaxSize().clip(RoundedCornerShape(999.dp)).background(Glass.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) { Text(text, style = pillStyle, color = GraphColors.label, maxLines = 1, softWrap = false) }
                    }
                }
                val line = androidx.compose.ui.text.buildAnnotatedString {
                    e.fields.forEachIndexed { i, (k, v) ->
                        if (i > 0) append("   ")
                        val f = byKey[k.trim()]
                        val kind = f?.let { com.arch.sns.core.domain.graph.GraphWire.kindOf(it) }
                        val url = (f?.get("value") as? String)?.trim()?.takeIf { it.isNotEmpty() }
                        withStyle(androidx.compose.ui.text.SpanStyle(color = GraphColors.muted)) { append(k) }
                        append(" ")
                        if (kind == "url" && url != null) {
                            appendInlineContent("u$i", "URL")
                            box("u$i", 16) { UrlHostIcon(url, { askUrl = it }, size = 16, tint = GraphColors.label) }
                        } else if (kind == "items" && listItemsOf(f).isNotEmpty()) {
                            // 리스트: 항목 알약 두 개까지 + `+N`.
                            val items = listItemsOf(f)
                            items.take(2).forEachIndexed { j, t ->
                                if (j > 0) append(" ")
                                appendInlineContent("l$i-$j", t)
                                pillBox("l$i-$j", t)
                            }
                            if (items.size > 2) withStyle(androidx.compose.ui.text.SpanStyle(color = GraphColors.muted)) { append(" +${items.size - 2}") }
                        } else if (kind == "check") {
                            appendInlineContent("c$i", if (v == "✓") "체크됨" else "체크 안 됨")
                            box("c$i", 14) {
                                CheckBoxMark(v == "✓", fill = GraphColors.label, line = GraphColors.muted, mark = GraphColors.canvas, size = 13.dp)
                            }
                        } else {
                            withStyle(
                                androidx.compose.ui.text.SpanStyle(
                                    color = GraphColors.label,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = if (hand) skin.handFamily else null,
                                ),
                            ) { append(v) }
                        }
                    }
                }
                Text(line, inlineContent = inline, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                UrlAskDialog(askUrl) { askUrl = null }
            }
            // 건 링크만(2026-11-17): 받은 링크 없음. 고리 기호는 제목 옆에만.
            if (e.links.isNotEmpty()) {
                LinkChipRow(e.links.map { it.first to it.second }, onLink = onLink)
            }
        }
        // 들어가기: 줄=잎 상세. `›`는 하위 있을 때만([Item.enter] 안). 잎만이면 자리만.
        if (onEnter != null) {
            val into = e.enter.latest
            Box(
                Modifier.size(width = 36.dp, height = 40.dp).clip(RoundedCornerShape(12.dp)).clickable { onEnter(e.enter) }
                    .semantics { contentDescription = "${into.title} 안으로" },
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

internal fun statusColor(s: PlanStatus) = when (s) {
    PlanStatus.Planned -> Planned
    PlanStatus.Held -> Held
    PlanStatus.Done -> DoneGreen
}

/** 타임라인 상태 pill(2026-11-23): 예정(호박)·완료(초록)·보류(장미) — 옅은 채움+테두리로 구분. 내 기록이면 눌러 고르기. */
@Composable
internal fun StatusPill(s: PlanStatus, onStatus: ((PlanStatus) -> Unit)?) {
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
            modifier = Modifier.pressScale(src).clip(RoundedCornerShape(999.dp))
                .background(StatusColors.soft(c))
                .border(1.5.dp, c.copy(alpha = 0.9f), RoundedCornerShape(999.dp))
                .then(if (onStatus != null) Modifier.pressClick(src) { open = true } else Modifier)
                .padding(horizontal = 8.dp, vertical = 3.dp)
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
 * 세리프 타이틀, 그 아래 흐린 [sub](`하위 기록 8개`, `장소 6곳`). 처음 화면은 머리 없음(2026-11-23).
 */
internal data class ViewHead(val block: com.arch.sns.core.domain.graph.GraphBlock?, val title: String, val sub: String)

@Composable
internal fun ViewHeadRow(h: ViewHead, modifier: Modifier = Modifier, compact: Boolean = false) {
    val kc = h.block?.let { GraphColors.keyword(it.keyword) }
    if (compact) {
        // 한 줄 머리(2026-11-24, 타임라인): 분류 색 짧은 막대, `@분류`, 타이틀. 개수 줄 없음.
        Row(modifier.padding(start = 4.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(3.dp).height(18.dp).clip(RoundedCornerShape(2.dp)).background(kc ?: GraphColors.label.copy(alpha = 0.5f)))
            Spacer(Modifier.width(8.dp))
            if (h.block != null) {
                Text(
                    "@${h.block.keyword}", color = com.arch.sns.core.designsystem.ArchPaper.onKeyword, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(kc!!).padding(horizontal = 7.dp, vertical = 1.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                h.title, color = GraphColors.label, fontSize = 15.sp, fontFamily = com.arch.sns.core.designsystem.SerifFamily, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
        return
    }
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

/**
 * 다음 일정 버튼(2026-11-30): 유리 카드 알약(높이 48). 왼쪽 하늘색 동그라미에 시계, 가운데 두 줄
 * `다음 일정`(작게)과 `18:30 한강 하프`(오늘이 아니면 `내일 08:00`, `12월 3일 08:00`), 오른쪽 방향 ↑/↓.
 */
@Composable
private fun NextScheduleButton(e: RecordTimeline.Item, now: Long, up: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val zone = remember { java.time.ZoneId.systemDefault() }
    val b = e.group.latest
    val whenText = remember(b.createdAt, now / 60_000) {
        val t = java.time.Instant.ofEpochMilli(b.createdAt).atZone(zone)
        val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val hm = "%02d:%02d".format(t.hour, t.minute)
        when (t.toLocalDate()) {
            today -> hm
            today.plusDays(1) -> "내일 $hm"
            else -> "${t.monthValue}월 ${t.dayOfMonth}일 $hm"
        }
    }
    val src = remember { MutableInteractionSource() }
    Row(
        modifier.pressScale(src).height(48.dp).widthIn(max = 260.dp)
            .shadow(10.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp))
            .background(PathPaint.current.panel)
            .border(1.dp, com.arch.sns.core.designsystem.ArchColors.accentGlow.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .pressClick(src, onClick = onClick)
            .padding(start = 8.dp, end = 12.dp)
            .semantics { contentDescription = "다음 일정 $whenText ${b.title}로 이동" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(Paper.accent), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(GraphIcons.Time, contentDescription = null, tint = Paper.accentInk, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f, fill = false)) {
            Text("다음 일정", color = GraphColors.muted, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(whenText, color = PathPaint.current.accentText, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Spacer(Modifier.width(6.dp))
                Text(b.title, color = GraphColors.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(if (up) "↑" else "↓", color = GraphColors.muted, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

/** 다음 일정 표시(2026-11-30): 타이틀 옆 하늘색 테두리 작은 알약 `다음`. */
@Composable
internal fun NextTag() {
    Text(
        "다음 일정",
        color = PathPaint.current.accentText,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(999.dp))
            .border(1.dp, PathPaint.current.accentText.copy(alpha = 0.8f), RoundedCornerShape(999.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

/** 날짜 옆 + 메뉴를 연 날(2026-11-30). 한 번에 하나. */
private var addMenuFor by androidx.compose.runtime.mutableStateOf<java.time.LocalDate?>(null)

/** 날짜 옆 + 메뉴: `새 기록`, `붙여넣기`(복사한 기록을 그날 맨 끝 시각으로). */
@Composable
private fun AddMenu(day: java.time.LocalDate, onAdd: (() -> Unit)?, onPaste: (() -> Unit)?) {
    if (onAdd == null || onPaste == null) return
    androidx.compose.material3.DropdownMenu(expanded = addMenuFor == day, onDismissRequest = { addMenuFor = null }, containerColor = Paper.white) {
        androidx.compose.material3.DropdownMenuItem(
            text = { Text("새 기록", color = Paper.ink, fontSize = 13.sp) },
            leadingIcon = { androidx.compose.material3.Icon(GraphIcons.Plus, contentDescription = null, tint = Paper.sub, modifier = Modifier.size(16.dp)) },
            onClick = { addMenuFor = null; onAdd() },
        )
        androidx.compose.material3.DropdownMenuItem(
            text = { Text("붙여넣기", color = Paper.ink, fontSize = 13.sp) },
            leadingIcon = { androidx.compose.material3.Icon(GraphIcons.Paste, contentDescription = null, tint = Paper.sub, modifier = Modifier.size(16.dp)) },
            onClick = { addMenuFor = null; onPaste() },
        )
    }
}

/** 맨 위 날짜 옆 뒤집기(2026-11-30). [newestFirst]면 지금 최신이 위. */
internal class Flip(val newestFirst: Boolean, val onFlip: () -> Unit)

/**
 * 뒤집기 알약: `최근순 ⇅`(오래된순이면 `오래된순 ⇅`), 하늘색 테두리 높이 26. 맨 위 날짜 머리 오른쪽 끝.
 * 누르면 순서가 뒤집혀 맨 위 날짜가 반대쪽 끝 날짜로 바뀐다.
 */
@Composable
internal fun FlipChip(f: Flip) {
    val src = remember { MutableInteractionSource() }
    val c = PathPaint.current.accentText
    Row(
        Modifier.pressScale(src).height(26.dp).clip(RoundedCornerShape(999.dp))
            .border(1.dp, c.copy(alpha = 0.7f), RoundedCornerShape(999.dp))
            .pressClick(src, onClick = f.onFlip)
            .padding(horizontal = 9.dp)
            .semantics { contentDescription = (if (f.newestFirst) "최근순" else "오래된순") + ", 누르면 뒤집기" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (f.newestFirst) "최근순" else "오래된순", color = c, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Spacer(Modifier.width(4.dp))
        Text("⇅", color = c, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

