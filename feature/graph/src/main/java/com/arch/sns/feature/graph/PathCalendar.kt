package com.arch.sns.feature.graph

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.arch.sns.core.designsystem.ArchColors
import com.arch.sns.core.designsystem.DayMarkSlot
import com.arch.sns.core.designsystem.LocalArchSkin
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.PlanStatus
import com.arch.sns.core.domain.graph.RecordCalendar
import com.arch.sns.core.domain.graph.RecordPath
import com.arch.sns.core.domain.graph.RecordTimeline
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 달력으로 보기(2026-11-23, 명세 "달력으로 보기", 기본 스킨 = 밤하늘). 계산은 [RecordCalendar].
 * 하루 기록은 점 + 타이틀(또는 도장), 기간 항목은 막대(또는 테이프). 날을 누르면 아래(넓으면 오른쪽) 그날 목록.
 * 옆으로 밀면 달 넘기기, 기록을 꾹 눌러 다른 날로 끌면 날짜만 옮김, 빈 날 꾹은 그날 새 기록.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PathCalendar(
    /** 그릴 기록: 타임라인과 같이 **잎만**(회차마다, 2026-11-24). */
    groups: List<RecordPath.Group>,
    /** 맨 위 머리. 처음 화면은 null(`모든 기록`과 개수 없음, 2026-11-23). */
    head: ViewHead?,
    onItem: (RecordPath.Group) -> Unit,
    onMove: (String, Long) -> Unit,
    onAddAt: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onEnter: ((RecordPath.Group) -> Unit)? = null,
    hasChildren: (RecordPath.Group) -> Boolean = { false },
    onSetStatus: (String, PlanStatus) -> Unit = { _, _ -> },
    canEdit: (GraphBlock) -> Boolean = { false },
    wide: Boolean = false,
    /** 날을 두 번 누르면 타임라인으로(그 날로 스크롤, 2026-11-23). */
    onOpenTimeline: (LocalDate) -> Unit = {},
    /** 지금 기록의 언제(있으면 그 달·날 기본). 없으면 오늘(2026-11-24). */
    focusDay: LocalDate? = null,
) {
    val zone = remember { java.time.ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zone) }
    val anchor = focusDay ?: today
    var month by remember(anchor) { mutableStateOf(YearMonth.from(anchor)) }
    // 기본 고른 날: 지금 기록의 언제, 없으면 오늘(점프 `오늘` 버튼 없음, 2026-11-23·24).
    var sel by remember(anchor) { mutableStateOf<LocalDate?>(anchor) }
    // 펼친 기록(12-10): 기록을 누르면 상세 창 대신 그날 목록에서 그 줄 아래로 요약을 펼친다. `자세히`로 상세.
    var opened by remember { mutableStateOf<String?>(null) }
    val entries = remember(groups) { RecordCalendar.entries(groups, zone) }
    // 하루 3개까지, 넘으면 2개 + `+N`(2026-11-23, 넓은 화면도 같음).
    val lanes = 3
    val weeks = remember(month, entries, lanes) { RecordCalendar.month(month, entries, lanes) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    // 스킨 토큰·슬롯(2026-11-23): 점 모눈·도장·테이프·폴라로이드는 [CalendarSkinMarks].
    val skin = LocalArchSkin.current

    val calendar: @Composable (Modifier) -> Unit = { m ->
        Column(
            m.then(
                if (skin.dottedPaper) {
                    Modifier
                        .background(Glass.copy(alpha = 0.03f))
                        .dottedPaperBackdrop(Glass.copy(alpha = 0.14f))
                } else {
                    Modifier
                },
            ),
        ) {
            if (head != null) ViewHeadRow(head)
            // 달 머리: `2026년 11월`, ‹ ›. 오늘로 점프하는 버튼은 없음 — 칸에서 오늘을 고르면 아래 목록(2026-11-23).
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    RecordCalendar.monthLabel(month),
                    color = GraphColors.label,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = skin.titleFamily,
                )
                Spacer(Modifier.weight(1f))
                MonthArrow(GraphIcons.ChevronLeft, "이전 달") { month = month.minusMonths(1) }
                MonthArrow(GraphIcons.ChevronRight, "다음 달") { month = month.plusMonths(1) }
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                listOf("일", "월", "화", "수", "목", "금", "토").forEachIndexed { i, d ->
                    Text(
                        d, color = weekdayColor(i), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f),
                    )
                }
            }
            CalendarGrid(
                weeks = weeks, month = month, today = today, sel = sel, lanes = lanes, wide = wide,
                entries = entries,
                onSelect = { d -> sel = if (sel == d) null else d; if (d.month != month.month) month = YearMonth.from(d) },
                onOpenTimeline = onOpenTimeline,
                onSwipe = { dir -> month = month.plusMonths(dir.toLong()) },
                // 칸의 기록을 누르면 그날을 고르고 아래 목록에서 그 기록 요약을 펼친다(12-10).
                onItem = { g ->
                    val e = entries.firstOrNull { it.block.id == g.latest.id }
                    if (e != null) { val d = sel?.takeIf { !it.isBefore(e.start) && !it.isAfter(e.end) } ?: e.start; sel = d; if (d.month != month.month) month = YearMonth.from(d) }
                    opened = g.latest.id
                },
                onMove = { e, day ->
                    if (day != e.start) {
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.GestureEnd)
                        onMove(e.block.id, RecordCalendar.moveTo(e.block.createdAt, day, zone))
                    }
                },
                onAddAt = { d -> onAddAt(RecordCalendar.newAt(d, entries, zone)) },
                canDrag = { e -> !e.period && canEdit(e.block) },
            )
        }
    }
    val dayList: @Composable (Modifier, LocalDate) -> Unit = { m, d ->
        val list = remember(entries, d) { RecordCalendar.onDay(entries, d) }
        DayList(
            day = d, today = today, list = list, modifier = m,
            onAdd = { onAddAt(RecordCalendar.newAt(d, entries, zone)) },
            // 기록 있으면 타임라인으로(날 두 번 누르기와 같음, 2026-11-24).
            onMore = list.takeIf { it.isNotEmpty() }?.let { { onOpenTimeline(d) } },
            onItem = onItem, onEnter = onEnter, hasChildren = hasChildren,
            onSetStatus = onSetStatus, canEdit = canEdit, wide = wide,
            opened = opened, onToggle = { id -> opened = if (opened == id) null else id },
        )
    }
    if (wide) {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(0.dp)) {
            calendar(Modifier.weight(1f))
            // 다이어리: 펼친 책 제본 그림자(2026-11-23).
            if (skin.dayMark == DayMarkSlot.Stamp) {
                Box(
                    Modifier
                        .width(18.dp)
                        .fillMaxHeight()
                        .background(
                            androidx.compose.ui.graphics.Brush.horizontalGradient(
                                listOf(Color.Black.copy(alpha = 0.18f), Color.Transparent),
                            ),
                        ),
                )
            } else {
                Spacer(Modifier.width(24.dp))
            }
            dayList(Modifier.width(380.dp).fillMaxHeight(), sel ?: today)
        }
    } else {
        // 폰: 달력 아래 바로 그날 목록(찾기 줄 자리 없음, 2026-11-23).
        Column(modifier) {
            calendar(Modifier.fillMaxWidth())
            sel?.let { dayList(Modifier.fillMaxWidth().weight(1f, fill = true).padding(top = 8.dp, bottom = 12.dp), it) }
        }
    }
}

private fun weekdayColor(i: Int): Color = when (i) {
    0 -> ArchColors.rise.copy(alpha = 0.85f)
    6 -> ArchColors.accentGlow.copy(alpha = 0.9f)
    else -> GraphColors.muted
}

@Composable
private fun MonthArrow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = GraphColors.label, modifier = Modifier.size(18.dp)) }
}

/** 주마다 한 줄. 칸(날짜·오늘·고름·사진 점) 위에 막대·점 층, 끄는 동안 떠 있는 칩과 놓을 칸. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CalendarGrid(
    weeks: List<RecordCalendar.Week>,
    month: YearMonth,
    today: LocalDate,
    sel: LocalDate?,
    lanes: Int,
    wide: Boolean,
    entries: List<RecordCalendar.Entry>,
    onSelect: (LocalDate) -> Unit,
    onOpenTimeline: (LocalDate) -> Unit,
    onSwipe: (Int) -> Unit,
    onItem: (RecordPath.Group) -> Unit,
    onMove: (RecordCalendar.Entry, LocalDate) -> Unit,
    onAddAt: (LocalDate) -> Unit,
    canDrag: (RecordCalendar.Entry) -> Boolean,
) {
    val skin = LocalArchSkin.current
    val laneH: Dp = if (wide) 20.dp else 16.dp
    val top0: Dp = if (wide) 26.dp else 22.dp
    val rowH: Dp = top0 + laneH * lanes + 6.dp
    val density = LocalDensity.current
    var swipe by remember { mutableStateOf(0f) }
    var drag by remember { mutableStateOf<RecordCalendar.Entry?>(null) }
    var dragPos by remember { mutableStateOf(Offset.Zero) }
    val swipeNow by rememberUpdatedState(onSwipe)
    val photoDays = remember(entries) {
        entries.filter { it.block.cover != null }.groupBy { it.start }.mapValues { it.value.first().block.cover!! }
    }
    BoxWithConstraints(
        Modifier.fillMaxWidth()
            .pointerInput(month) {
                val need = 72.dp.toPx()
                detectHorizontalDragGestures(
                    onDragEnd = {
                        when {
                            swipe > need -> swipeNow(-1)
                            swipe < -need -> swipeNow(1)
                        }
                        swipe = 0f
                    },
                    onDragCancel = { swipe = 0f },
                ) { ch, dx -> if (drag == null) { swipe += dx; ch.consume() } }
            }
            .graphicsLayer { translationX = swipe * 0.35f; alpha = 1f - (abs(swipe) / 900f).coerceAtMost(0.3f) },
    ) {
        val cellW = maxWidth / 7
        val cellPx = with(density) { cellW.toPx() }
        val rowPx = with(density) { rowH.toPx() }
        fun dayAt(p: Offset): LocalDate? {
            val wi = (p.y / rowPx).toInt()
            val ci = (p.x / cellPx).toInt().coerceIn(0, 6)
            return weeks.getOrNull(wi)?.days?.getOrNull(ci)
        }
        val target = drag?.let { dayAt(dragPos) }
        Column(Modifier.fillMaxWidth().border(width = 0.dp, color = Color.Transparent)) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Glass.copy(alpha = 0.10f)))
            weeks.forEachIndexed { wi, wk ->
                Box(Modifier.fillMaxWidth().height(rowH)) {
                    Row(Modifier.fillMaxSize()) {
                        wk.days.forEach { d ->
                            val inMonth = d.month == month.month && d.year == month.year
                            val isSel = d == sel
                            val isToday = d == today
                            val count = entries.count { it.covers(d) }
                            Box(
                                Modifier.weight(1f).fillMaxSize().padding(1.dp).clip(RoundedCornerShape(10.dp))
                                    // 오늘 칸은 옅은 하늘빛을 깔아 멀리서도 보이게(2026-11-24).
                                    .background(
                                        when {
                                            isSel -> ArchColors.accentGlow.copy(alpha = 0.12f)
                                            isToday && !skin.dottedPaper -> ArchColors.accentGlow.copy(alpha = 0.07f)
                                            else -> Color.Transparent
                                        },
                                    )
                                    .then(if (isSel) Modifier.border(1.5.dp, ArchColors.accentGlow, RoundedCornerShape(10.dp)) else Modifier)
                                    .graphicsLayer { alpha = if (inMonth) 1f else 0.35f }
                                    .combinedClickable(
                                        onClick = { onSelect(d) },
                                        // 기록 있는 날만 타임라인으로(2026-11-23).
                                        onDoubleClick = { if (count > 0) onOpenTimeline(d) },
                                        onLongClick = withBuzz { onAddAt(d) },
                                    )
                                    .semantics {
                                        contentDescription = if (count > 0) "${RecordCalendar.dayLabel(d)}요일, 기록 ${count}개. 두 번 누르면 타임라인"
                                        else "${RecordCalendar.dayLabel(d)}요일, 기록 없음"
                                    },
                            ) {
                                val dow = d.dayOfWeek.value % 7
                                // 오늘: 채움 원 대신 하늘색 고리(밤하늘 결, 2026-11-23). 고른 날 테두리와 겹쳐도 이중 채움 없음.
                                val dayNum: @Composable () -> Unit = {
                                    Text(
                                        "${d.dayOfMonth}",
                                        fontSize = if (wide) 12.sp else 11.5.sp,
                                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.SemiBold,
                                        fontFamily = if (skin.dottedPaper) skin.titleFamily else null,
                                        color = when {
                                            isToday && skin.dayMark != DayMarkSlot.Stamp -> ArchColors.skyEdge
                                            isToday -> GraphColors.label
                                            dow == 0 || dow == 6 -> weekdayColor(dow)
                                            else -> GraphColors.label
                                        },
                                    )
                                }
                                Box(
                                    Modifier.padding(start = 4.dp, top = 3.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    when {
                                        isToday && skin.dayMark == DayMarkSlot.Stamp ->
                                            DiaryTodayRing(18.dp, ArchColors.accentGlow, dayNum)
                                        // 오늘(2026-11-24 다시): 하늘빛으로 채운 동그라미에 진한 남색 숫자, 둘레에 은은한 빛.
                                        isToday -> Box(
                                            Modifier.size(20.dp)
                                                .drawBehind {
                                                    drawCircle(
                                                        androidx.compose.ui.graphics.Brush.radialGradient(
                                                            listOf(ArchColors.accentGlow.copy(alpha = 0.45f), ArchColors.accentGlow.copy(alpha = 0f)),
                                                            radius = size.minDimension,
                                                        ),
                                                        radius = size.minDimension,
                                                    )
                                                }
                                                .clip(CircleShape)
                                                .background(ArchColors.accentGlow),
                                            contentAlignment = Alignment.Center,
                                        ) { dayNum() }
                                        else -> Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) { dayNum() }
                                    }
                                }
                                photoDays[d]?.let { cover ->
                                    CalendarCoverThumb(
                                        cover = cover,
                                        skin = skin,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(top = 3.dp, end = 3.dp)
                                            .then(
                                                if (skin.cover == com.arch.sns.core.designsystem.CoverSlot.Polaroid) {
                                                    Modifier.size(width = 16.dp, height = 18.dp)
                                                } else {
                                                    Modifier.size(14.dp)
                                                },
                                            ),
                                    )
                                }
                            }
                        }
                    }
                    // 막대·점 / 테이프·도장(2026-11-23): 슬롯으로 겉만. 누르면 상세, 꾹 끌면 날짜 옮기기.
                    wk.segs.forEach { s ->
                        val e = s.entry
                        val ghost = drag?.block?.id == e.block.id
                        val x = cellW * s.col + 3.dp
                        val y = top0 + laneH * s.lane
                        val markMod = Modifier
                            .offset(x = x, y = y)
                            .width(cellW * s.span - 6.dp)
                            .height(laneH - 3.dp)
                            .graphicsLayer { alpha = if (ghost) 0.25f else if (e.status == PlanStatus.Held) 0.5f else 1f }
                            .pointerInput(e.block.id) { detectTapGestures(onTap = { onItem(e.group) }) }
                            .then(
                                if (!canDrag(e)) Modifier
                                else Modifier.pointerInput(e.block.id, wi, s.col, s.lane) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { local ->
                                            drag = e
                                            dragPos = Offset(with(density) { x.toPx() } + local.x, wi * rowPx + with(density) { y.toPx() } + local.y)
                                        },
                                        onDrag = { ch, d -> ch.consume(); dragPos += d },
                                        onDragEnd = {
                                            val to = dayAt(dragPos)
                                            drag = null
                                            if (to != null) onMove(e, to)
                                        },
                                        onDragCancel = { drag = null },
                                    )
                                },
                            )
                            .semantics { contentDescription = "${e.block.title}, ${e.time}" }
                        if (e.period) {
                            CalendarPeriodMark(e, skin, wide, markMod)
                        } else {
                            CalendarDayMark(e, skin, wide, markMod.padding(horizontal = 2.dp))
                        }
                    }
                    wk.more.forEach { (col, n) ->
                        Text(
                            "+$n", color = GraphColors.muted, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold,
                            // 그날 마지막 줄 자리(도메인이 비워 둠).
                            modifier = Modifier.offset(x = cellW * col + 6.dp, y = top0 + laneH * (lanes - 1)),
                        )
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Glass.copy(alpha = 0.10f)))
            }
        }
        // 끄는 동안: 놓을 칸 점선, 손가락을 따라 떠 있는 칩, 위에 `11월 26일 목으로 옮기기`.
        val dragging = drag
        if (dragging != null && target != null) {
            val wi = weeks.indexOfFirst { target in it.days }
            val ci = weeks.getOrNull(wi)?.days?.indexOf(target) ?: -1
            if (wi >= 0 && ci >= 0) {
                Box(
                    Modifier.offset(x = cellW * ci + 1.dp, y = rowH * wi + 1.dp + 1.dp * (wi + 1))
                        .width(cellW - 2.dp).height(rowH - 2.dp).zIndex(2f)
                        .border(1.5.dp, ArchColors.accentGlow, RoundedCornerShape(10.dp))
                        .background(ArchColors.accentGlow.copy(alpha = 0.10f), RoundedCornerShape(10.dp)),
                )
            }
            val kc = GraphColors.record(dragging.block)
            Row(
                Modifier.offset { IntOffset((dragPos.x - 30.dp.toPx()).roundToInt(), (dragPos.y - 26.dp.toPx()).roundToInt()) }
                    .zIndex(3f).graphicsLayer { scaleX = 1.08f; scaleY = 1.08f; rotationZ = -2f }
                    .clip(RoundedCornerShape(6.dp)).background(GraphColors.canvasGlow)
                    .border(1.5.dp, ArchColors.accentGlow, RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(kc))
                Spacer(Modifier.width(5.dp))
                Text(dragging.block.title, color = GraphColors.label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            if (target != dragging.start) {
                Text(
                    "${RecordCalendar.dayLabel(target)}으로 옮기기", color = Paper.accentInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.TopCenter).offset(y = (-34).dp).zIndex(3f)
                        .clip(RoundedCornerShape(999.dp)).background(Paper.accent).padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }
    }
}

/** 그날 목록(2026-11-23·24): 기본은 타임라인 줄 모양. 다이어리면 [DiaryDayPage]. 머리 `더보기`·`+`. */
@Composable
private fun DayList(
    day: LocalDate,
    today: LocalDate,
    list: List<RecordCalendar.Entry>,
    onAdd: () -> Unit,
    onItem: (RecordPath.Group) -> Unit,
    onEnter: ((RecordPath.Group) -> Unit)?,
    hasChildren: (RecordPath.Group) -> Boolean,
    onSetStatus: (String, PlanStatus) -> Unit,
    canEdit: (GraphBlock) -> Boolean,
    wide: Boolean,
    modifier: Modifier = Modifier,
    /** 타임라인으로(기록 있을 때). 없으면 `더보기` 숨김. */
    onMore: (() -> Unit)? = null,
    /** 요약을 펼친 기록 id(12-10). */
    opened: String? = null,
    onToggle: (String) -> Unit = {},
) {
    val skin = LocalArchSkin.current
    if (skin.dayMark == DayMarkSlot.Stamp) {
        DiaryDayPage(
            day = day, today = today, list = list, skin = skin,
            onAdd = onAdd, onMore = onMore, onItem = onItem, onEnter = onEnter, hasChildren = hasChildren,
            onSetStatus = onSetStatus, canEdit = canEdit, wide = wide, modifier = modifier,
        )
        return
    }
    val rel = when (day) {
        today -> "오늘"
        today.plusDays(1) -> "내일"
        today.minusDays(1) -> "어제"
        else -> null
    }
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(Glass.copy(alpha = 0.06f))
            .border(1.dp, Glass.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
            // 아래 여백(2026-11-30): 마지막 줄이 카드 끝에 붙어 보여 14dp.
            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 14.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(RecordCalendar.dayLabel(day), color = GraphColors.label, fontSize = if (wide) 17.sp else 15.sp, fontWeight = FontWeight.Bold)
            if (rel != null) {
                Spacer(Modifier.width(6.dp))
                Text(rel, color = Paper.accentInk, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(Paper.accent).padding(horizontal = 8.dp, vertical = 1.dp))
            }
            Spacer(Modifier.width(6.dp))
            Text("기록 ${list.size}개", color = GraphColors.muted, fontSize = 11.5.sp)
            Spacer(Modifier.weight(1f))
            if (onMore != null) {
                Text(
                    "더보기",
                    color = PathPaint.current.accentText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onMore)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .semantics { contentDescription = "타임라인에서 더 보기" },
                )
                Spacer(Modifier.width(2.dp))
            }
            Box(
                Modifier.size(28.dp).clip(CircleShape)
                    .then(if (rel == "오늘") Modifier.background(Paper.accent) else Modifier.border(1.dp, Glass.copy(alpha = 0.35f), CircleShape))
                    .clickable(onClick = onAdd).semantics { contentDescription = "이 날로 새 기록" },
                contentAlignment = Alignment.Center,
            ) { Text("+", color = if (rel == "오늘") Paper.accentInk else GraphColors.label, fontSize = 16.sp) }
        }
        if (list.isEmpty()) {
            Text("이 날은 기록이 없어요", color = GraphColors.muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 14.dp))
        }
        LazyColumn(Modifier.fillMaxWidth()) {
            items(list, key = { it.block.id }) { e ->
                DayRow(e, { onToggle(e.block.id) }, onEnter, hasChildren, onSetStatus, canEdit, open = opened == e.block.id)
                if (opened == e.block.id) DaySummary(e) { onItem(e.group) }
            }
        }
    }
}

@Composable
private fun DayRow(
    e: RecordCalendar.Entry,
    onTap: () -> Unit,
    onEnter: ((RecordPath.Group) -> Unit)?,
    hasChildren: (RecordPath.Group) -> Boolean,
    onSetStatus: (String, PlanStatus) -> Unit,
    canEdit: (GraphBlock) -> Boolean,
    open: Boolean = false,
) {
    val kc = GraphColors.record(e.block)
    val fields = remember(e.block.id, e.block.wire) {
        RecordTimeline.details(e.block).first.joinToString("   ") { (k, v) -> "$k $v" }
    }
    Row(
        Modifier.fillMaxWidth().border(width = 0.dp, color = Color.Transparent).clip(RoundedCornerShape(10.dp))
            .background(if (open) Glass.copy(alpha = 0.06f) else Color.Transparent)
            .clickable(onClick = onTap).padding(vertical = 9.dp)
            .semantics { contentDescription = "${e.block.title}, ${if (open) "요약 접기" else "요약 보기"}" },
        verticalAlignment = Alignment.Top,
    ) {
        Text(if (e.period) "기간" else e.time, color = GraphColors.label, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(40.dp))
        Box(
            Modifier.padding(top = 5.dp).size(10.dp).clip(CircleShape)
                .graphicsLayer { alpha = if (e.status == PlanStatus.Held) 0.5f else 1f }
                .then(if (e.status == PlanStatus.Done) Modifier.background(kc) else Modifier.border(2.dp, kc, CircleShape)),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    e.block.title, color = GraphColors.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = SerifFamily,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                StatusPill(e.status, if (canEdit(e.block)) ({ st -> onSetStatus(e.block.id, st) }) else null)
            }
            // 펼치면 아래 요약에 항목이 다 나오니 한 줄 미리보기는 숨김.
            if (fields.isNotEmpty() && !open) {
                Text(fields, color = GraphColors.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
            }
        }
        if (onEnter != null && hasChildren(e.group)) {
            Box(
                Modifier.size(width = 36.dp, height = 36.dp).clip(RoundedCornerShape(12.dp)).clickable { onEnter(e.group) }
                    .semantics { contentDescription = "${e.block.title} 안으로" },
                contentAlignment = Alignment.Center,
            ) { Text("›", color = GraphColors.muted, fontSize = 22.sp) }
        }
    }
}

/**
 * 그날 목록의 요약(12-10): 기록 줄을 누르면 바로 아래 펼친다. 분류·요약(부제)·항목 전부(한 줄에 하나)·본문 앞 3줄,
 * 맨 아래 `자세히 보기 ›`(상세 창). 다시 누르면 접힘.
 */
@Composable
private fun DaySummary(e: RecordCalendar.Entry, onDetail: () -> Unit) {
    val b = e.block
    val fields = remember(b.id, b.wire) { RecordTimeline.details(b).first }
    Column(
        Modifier.fillMaxWidth().padding(start = 50.dp, end = 4.dp, bottom = 10.dp)
            .clip(RoundedCornerShape(12.dp)).background(Glass.copy(alpha = 0.05f)).padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text("@${b.keyword}", color = GraphColors.keyword(b.keyword), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        b.subtitle?.takeIf { it.isNotBlank() }?.let {
            Text(it, color = GraphColors.label, fontSize = 13.5.sp, modifier = Modifier.padding(top = 4.dp))
        }
        fields.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text(k, color = GraphColors.muted, fontSize = 12.5.sp, modifier = Modifier.width(84.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(v, color = GraphColors.label, fontSize = 13.sp, modifier = Modifier.weight(1f))
            }
        }
        b.body?.takeIf { it.isNotBlank() }?.let {
            Text(it, color = GraphColors.label.copy(alpha = 0.85f), fontSize = 13.sp, lineHeight = 19.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        }
        if (fields.isEmpty() && b.subtitle.isNullOrBlank() && b.body.isNullOrBlank()) {
            Text("적은 항목이 없어요", color = GraphColors.muted, fontSize = 12.5.sp, modifier = Modifier.padding(top = 4.dp))
        }
        Text(
            "자세히 보기 ›", color = PathPaint.current.accentText, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.align(Alignment.End).padding(top = 6.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onDetail).padding(horizontal = 8.dp, vertical = 6.dp),
        )
    }
}
