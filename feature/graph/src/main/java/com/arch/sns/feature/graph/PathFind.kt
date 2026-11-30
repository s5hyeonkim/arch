package com.arch.sns.feature.graph

import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.min
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.graph.RecordPath
import com.arch.sns.core.ui.RemoteImage
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.sin

/** 날짜: `11월 14일`, 올해가 아니면 `’25 10월 26일`. */
internal fun pathDate(millis: Long, today: LocalDate = LocalDate.now()): String {
    if (millis <= 0L) return ""
    val d = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
    val md = "${d.monthValue}월 ${d.dayOfMonth}일"
    return if (d.year == today.year) md else "’%02d %s".format(d.year % 100, md)
}

/** 회차 목록 시각 `14:30`(2026-11-17). */
internal fun crumbTime(millis: Long): String {
    if (millis <= 0L) return ""
    val t = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    return "%02d:%02d".format(t.hour, t.minute)
}

/** crumbs 날짜: 올해면 `mm/dd`, 아니면 `yy/mm/dd`(2026-11-17). */
internal fun crumbDate(millis: Long, today: LocalDate = LocalDate.now()): String {
    if (millis <= 0L) return ""
    val d = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
    val md = "%02d/%02d".format(d.monthValue, d.dayOfMonth)
    return if (d.year == today.year) md else "%02d/%s".format(d.year % 100, md)
}

/**
 * crumbs 옆 날짜(2026-11-19). 탭=회차 고르기(둘 이상)만.
 * 언제 고치기는 여기 두지 않음(편집·회차 줄 점 꾹, 2026-11-19).
 * 표 모드: [onPickAll]이 있으면 메뉴 맨 위 **전체**(모든 회차 직속 하위, 2026-11-20).
 */
@Composable
internal fun CrumbDateDrop(
    records: List<GraphBlock>,
    current: GraphBlock,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    allSelected: Boolean = false,
    onPickAll: (() -> Unit)? = null,
) {
    if (records.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    val multi = records.size > 1
    val showAll = onPickAll != null && multi
    val recentFirst = remember(records) { records.asReversed() }
    val density = LocalDensity.current
    val size = if (large) 11.5.sp else 10.5.sp
    // 채운 pill(2026-11-17): 하늘색 바탕에 짙은 글씨, crumbs와 세로 가운데.
    Box(modifier.padding(start = 5.dp)) {
        Text(
            buildString {
                if (multi) append("회차 ")
                if (allSelected && showAll) append("전체")
                else append(crumbDate(current.createdAt))
                if (multi) append(if (open) " ▴" else " ▾")
            },
            color = Paper.accentInk,
            fontSize = size,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(Paper.accent)
                .then(
                    if (multi) Modifier
                        .clickable { open = !open }
                        .semantics { contentDescription = if (allSelected && showAll) "회차 전체" else "회차 고르기" }
                    else Modifier.semantics { contentDescription = "기록 날짜" },
                )
                .padding(horizontal = 8.dp, vertical = 2.dp),
        )
        if (open && multi) {
            Popup(
                alignment = Alignment.TopStart,
                offset = IntOffset(0, with(density) { 28.dp.roundToPx() }),
                onDismissRequest = { open = false },
                properties = PopupProperties(focusable = true),
            ) {
                Column(
                    Modifier
                        .width(175.dp)
                        .shadow(12.dp, RoundedCornerShape(14.dp))
                        .clip(RoundedCornerShape(14.dp))
                        .background(Paper.white)
                        .padding(vertical = 6.dp),
                ) {
                    Text(
                        "회차 ${records.size}",
                        color = Paper.sub,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 14.dp, top = 4.dp, bottom = 6.dp),
                    )
                    if (showAll) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (allSelected) Paper.accent else Color.Transparent)
                                .clickable {
                                    open = false
                                    if (!allSelected) onPickAll!!()
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .semantics { contentDescription = "회차 전체" },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "전체",
                                color = if (allSelected) Paper.accentInk else Paper.ink,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.weight(1f))
                            if (allSelected) Text("✓", color = Paper.accentInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
                        recentFirst.forEachIndexed { i, b ->
                            val cur = !allSelected && b.id == current.id
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (cur) Paper.accent else Color.Transparent)
                                    .clickable {
                                        open = false
                                        if (!cur) onPick(b.id)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    crumbDate(b.createdAt),
                                    color = if (cur) Paper.accentInk else Paper.ink,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    "  " + crumbTime(b.createdAt),
                                    color = if (cur) Paper.accentInk.copy(alpha = 0.75f) else Paper.sub,
                                    fontSize = 11.5.sp,
                                )
                                if (i == 0) {
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "최근",
                                        color = Paper.accentInk,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clip(RoundedCornerShape(999.dp))
                                            .background(if (cur) Paper.white.copy(alpha = 0.7f) else Paper.accent)
                                            .padding(horizontal = 6.dp, vertical = 1.dp),
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                if (cur) Text("✓", color = Paper.accentInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 같은 기록 회차 줄: `총 N개`, 회차마다 점과 날짜.
 * 줄 길이는 고정하고 점만 나눈다(2026-11-18). 누르면 그 회차, 꾹 누르면 언제 바꾸기.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PathTimeline(
    records: List<GraphBlock>,
    current: String,
    onPick: (String) -> Unit,
    onEditTime: (String) -> Unit,
    modifier: Modifier = Modifier,
    spec: com.arch.sns.core.domain.graph.PathSizing.Spec,
) {
    val col = GraphColors.keyword(records.first().keyword)
    // 한 번에 [spec.lineDots]개까지(폰 7, 2026-11-24). 넘으면 오른쪽 ‹ ›로 그만큼 넘긴다. 지금 회차가 바뀌면 다시 지금이 보이게.
    val curIdx = records.indexOfFirst { it.id == current }
    var winStart by remember(records.size, current) { mutableStateOf<Int?>(null) }
    val win = spec.dotWindow(records.size, curIdx, winStart)
    val all = records
    val records = all.subList(win.first, win.last + 1)
    val more = all.size > records.size
    // 줄 길이 고정, 점만 나눔(2026-11-18, PathSizing.dotRow). `총 N개`는 첫 점 바로 위.
    BoxWithConstraints(modifier) {
        val row = spec.dotRow(records.size, maxWidth.value)
        val inset = com.arch.sns.core.domain.graph.PathSizing.DOT_INSET.dp
        val start = row.start.dp
        val gap = row.gap.dp
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "총 ${all.size}개", color = GraphColors.label.copy(alpha = 0.85f), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = (start - 6.dp).coerceAtLeast(0.dp), bottom = 2.dp),
                )
                if (more) {
                    Text(
                        "  ${win.first + 1}–${win.last + 1}", color = GraphColors.muted, fontSize = 10.5.sp,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
            }
            // 넘기기(2026-11-24): 버튼 대신 줄을 옆으로 밀기. 왼쪽으로 밀면 뒤(최근) 회차, 오른쪽이면 앞 회차.
            // 미는 동안 줄이 손가락을 조금 따라오고, 48dp 넘게 밀고 놓으면 [lineDots]개만큼 넘긴다.
            var swipe by remember { mutableStateOf(0f) }
            val n = spec.lineDots
            val canBack = win.first > 0
            val canNext = win.last < all.size - 1
            Box(
                Modifier.fillMaxWidth().width(row.content.dp)
                    .then(
                        if (!more) Modifier
                        else Modifier
                            .pointerInput(win.first, all.size) {
                                val need = 48.dp.toPx()
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        when {
                                            swipe < -need && canNext -> winStart = win.first + n
                                            swipe > need && canBack -> winStart = win.first - n
                                        }
                                        swipe = 0f
                                    },
                                    onDragCancel = { swipe = 0f },
                                ) { ch, dx ->
                                    ch.consume()
                                    val can = (dx < 0 && canNext) || (dx > 0 && canBack)
                                    swipe += if (can) dx else dx * 0.25f
                                }
                            }
                            .graphicsLayer { translationX = swipe * 0.35f; alpha = 1f - (kotlin.math.abs(swipe) / 600f).coerceAtMost(0.3f) }
                            .semantics { contentDescription = "회차 ${win.first + 1}부터 ${win.last + 1}까지, 옆으로 밀어 넘기기" },
                    ),
            ) {
                Canvas(Modifier.fillMaxWidth().height(28.dp)) {
                    // 고정 줄: 첫 점 가운데 ~ 마지막 점 가운데.
                    if (records.size > 1) {
                        val y = size.height / 2
                        drawLine(col.copy(alpha = 0.4f), Offset(start.toPx(), y), Offset((start + row.length.dp).toPx(), y), 1.dp.toPx())
                    }
                }
                records.forEachIndexed { k, b ->
                    val cur = b.id == current
                    // 점·날짜 모두 누르기(날짜만 눌러도 그 회차로, 2026-11-17). 누르는 칸은 날짜 폭(56dp).
                    Column(
                        Modifier.offset(x = start + gap * k - inset).width(inset * 2)
                            .combinedClickable(
                                onClickLabel = "이 회차 보기", onLongClickLabel = "언제 바꾸기",
                                onLongClick = withBuzz { onEditTime(b.id) }, onClick = { if (!cur) onPick(b.id) },
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        TimelineDot(cur, col)
                        Text(
                            pathDate(b.createdAt),
                            color = if (cur) GraphColors.label else GraphColors.muted,
                            fontSize = 10.5.sp,
                            fontWeight = if (cur) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineDot(cur: Boolean, col: Color) {
    Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(28.dp)) {
            drawCircle(if (cur) col else col.copy(alpha = 0.55f), (if (cur) 5f else 4f) * density)
            if (cur) drawCircle(GraphColors.label.copy(alpha = 0.8f), 9f * density, style = Stroke(1.3f * density))
        }
    }
}


/**
 * 빠른 기록 추가(2026-11-30): 최근 만든 같은 기록 4개. 상위 › 타이틀.
 * 누르면 같은 기록 추가(분류·타이틀·상위 채움).
 */
@Composable
internal fun QuickChips(
    items: List<RecordPath.QuickAdd>,
    onAddSame: (String) -> Unit,
    modifier: Modifier,
) {
    if (items.isEmpty()) return
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.Start),
    ) {
        items.forEach { q ->
            val b = q.group.latest
            val c = GraphColors.keyword(b.keyword)
            val label = if (q.parentTitle.isNullOrBlank()) b.title else "${q.parentTitle} › ${b.title}"
            Row(
                Modifier.height(38.dp).widthIn(max = 200.dp).clip(RoundedCornerShape(12.dp))
                    .background(Brush.verticalGradient(listOf(c.copy(alpha = 0.22f), c.copy(alpha = 0.10f))))
                    .border(1.dp, c.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .clickable { onAddSame(b.id) }
                    .semantics { contentDescription = "$label 같은 기록 추가" }
                    .padding(start = 7.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(22.dp).clip(CircleShape).background(c), contentAlignment = Alignment.Center) {
                    Text("+", color = Paper.onKeyword, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(7.dp))
                Column(Modifier.widthIn(max = 150.dp)) {
                    val parent = q.parentTitle
                    if (!parent.isNullOrBlank()) {
                        Text(
                            parent,
                            color = GraphColors.muted,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        b.title,
                        color = GraphColors.label,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * 아래 입력줄: 치면 궤도에 찾은 기록, 이동(Go)이면 첫 기록으로 가거나 없으면 그 타이틀로 새 기록.
 * **최근 검색**(2026-11-30): 입력칸을 눌러 비어 있으면 위에 최근 검색어 알약(6개까지, 이 기기에만, 최근 것 왼쪽).
 * 누르면 그 말로 찾고, 끝의 `지우기`로 모두 지움. 저장은 이동(Go)했을 때와 두 글자 넘게 친 채 입력칸을 떠날 때.
 */
@Composable
internal fun PathSearchBar(text: String, onChange: (String) -> Unit, onGo: (String) -> Unit) {
    var q by remember { mutableStateOf(text) }
    LaunchedEffect(text) { if (text.isEmpty() && q.isNotBlank()) q = "" }
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("graph_view", android.content.Context.MODE_PRIVATE) }
    var recent by remember { mutableStateOf(com.arch.sns.core.domain.graph.RecentWords.read(prefs.getString("recent_search", null))) }
    fun keep(word: String) {
        val next = com.arch.sns.core.domain.graph.RecentWords.add(recent, word)
        if (next != recent) { recent = next; prefs.edit().putString("recent_search", com.arch.sns.core.domain.graph.RecentWords.write(next)).apply() }
    }
    var focused by remember { mutableStateOf(false) }
    Column {
        if (focused && q.isEmpty() && recent.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                recent.forEach { w ->
                    Row(
                        Modifier.height(32.dp).clip(RoundedCornerShape(999.dp)).background(Paper.bg)
                            .border(1.dp, Paper.border, RoundedCornerShape(999.dp))
                            .clickable { q = w; onChange(w) }
                            .padding(horizontal = 12.dp)
                            .semantics { contentDescription = "최근 검색 $w" },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(GraphIcons.Time, contentDescription = null, tint = Paper.sub, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(w, color = Ink, fontSize = 13.sp, maxLines = 1)
                    }
                }
                Text(
                    "지우기", color = Paper.sub, fontSize = 12.sp,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                        .clickable { recent = emptyList(); prefs.edit().remove("recent_search").apply() }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .semantics { contentDescription = "최근 검색 모두 지우기" },
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(14.dp)).background(Paper.bg).padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(GraphIcons.Search, contentDescription = null, tint = Paper.sub, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (q.isEmpty()) Text("기록하거나 찾기", color = Paper.faint, fontSize = 15.sp)
                BasicTextField(
                    q, { q = it; onChange(it) },
                    singleLine = true,
                    textStyle = TextStyle(color = Ink, fontSize = 15.sp),
                    cursorBrush = SolidColor(Ink),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { keep(q); onGo(q) }),
                    modifier = Modifier.fillMaxWidth()
                        .onFocusChanged { f ->
                            if (focused && !f.isFocused && q.trim().length >= 2) keep(q)
                            focused = f.isFocused
                        }
                        .semantics { contentDescription = "기록하거나 찾기" },
                )
            }
            if (q.isNotEmpty()) {
                Text(
                    "×", color = Paper.sub, fontSize = 17.sp,
                    modifier = Modifier.clip(CircleShape).clickable { q = ""; onChange("") }.padding(horizontal = 10.dp, vertical = 4.dp)
                        .semantics { contentDescription = "지우기" },
                )
            }
        }
    }
}
