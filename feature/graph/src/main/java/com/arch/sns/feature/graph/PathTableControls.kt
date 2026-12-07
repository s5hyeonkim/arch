package com.arch.sns.feature.graph

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.graph.RecordTable

/*
 * 표 칸·칩·링크 창(2026-11-17).
 */


@Composable
internal fun SumCells(sheet: RecordTable.Sheet, bg: Color, onAgg: (String, String, String) -> Unit) {
    sheet.columns.forEachIndexed { j, c ->
        // `합계`·`평균` 글자는 왼쪽, 값은 오른쪽(숫자 정렬, 2026-11-17).
        GridCell(widthOf(c), RowH, bg) {
            sheet.sums[j]?.let { (label, value) ->
                // 누르면 이 항목만 합계 ↔ 평균(2026-11-17).
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable { onAgg(sheet.keyword, c.key, label) }
                        .padding(vertical = 6.dp)
                        .semantics { contentDescription = "${c.key} $label $value, 누르면 ${if (label == "합계") "평균" else "합계"}으로" },
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text("$label ▾", color = Paper.sub, fontSize = 10.5.sp, maxLines = 1)
                    Spacer(Modifier.weight(1f).widthIn(min = 4.dp))
                    Text(value, color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}

/** 칸 고치기(2026-11-17): 내 기록의 칸을 눌러 그 자리에서 고친다. 표마다 하나. */

@Composable
internal fun DraftCell(
    width: Dp,
    value: String,
    onValue: (String) -> Unit,
    hint: String,
    red: Boolean,
    tone: Tone,
    label: String,
    height: Dp = RowH,
    onFocus: (Boolean) -> Unit,
    onDone: () -> Unit,
) {
    // 햅틱(2026-11-18): 체크 켜기·끄기.
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    var on by remember { mutableStateOf(false) }
    Box(
        Modifier.width(width).height(height).background(if (on) TableBg else tone.add)
            .border(if (on || red) 1.5.dp else 0.5.dp, if (red) Paper.error else if (on) tone.ring else tone.grid)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        AddField(
            value = value,
            onValue = onValue,
            hint = hint,
            hintColor = if (red) Paper.error else null,
            soft = true,
            label = label,
            onFocus = { on = it; onFocus(it) },
            onDone = onDone,
        )
    }
}

/** 칸 그 자리에서 고치기: 테두리, 바로 키보드. 완료나 밖을 누르면 [onDone](받아들이면 true). 틀린 값이면 빨간 테두리, 밖으로 나가면 취소. */
@Composable
internal fun EditCell(width: Dp, init: String, ring: Color, label: String, height: Dp = RowH, onDone: (String) -> Boolean, onCancel: () -> Unit) {
    var tfv by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(init, androidx.compose.ui.text.TextRange(init.length))) }
    var wrong by remember { mutableStateOf(false) }
    var had by remember { mutableStateOf(false) }
    var closed by remember { mutableStateOf(false) }
    val fr = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
    Box(
        Modifier.width(width).height(height).background(TableBg).border(1.5.dp, if (wrong) Paper.error else ring).padding(horizontal = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicTextField(
            value = tfv,
            onValueChange = { tfv = it; wrong = false },
            singleLine = true,
            textStyle = TextStyle(color = Paper.ink, fontSize = 13.sp, textAlign = TextAlign.Start),
            cursorBrush = SolidColor(Paper.ink),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (!closed) { if (onDone(tfv.text)) closed = true else wrong = true } }),
            modifier = Modifier.fillMaxWidth().focusRequester(fr)
                .onFocusChanged { f ->
                    if (had && !f.isFocused && !closed) {
                        closed = true
                        if (!onDone(tfv.text)) onCancel()
                    }
                    had = f.isFocused
                }
                .semantics { contentDescription = label },
        )
    }
}

@Composable
internal fun AddField(
    value: String,
    onValue: (String) -> Unit,
    hint: String,
    /** 힌트를 흐리고 가늘게. */
    soft: Boolean = false,
    /** 힌트 색을 따로(빨간 `타이틀 입력`). */
    hintColor: Color? = null,
    /** 있으면 힌트를 이 색 pill로 감싼다(`+기록`, `+항목`). */
    pill: Color? = null,
    /** 접근성 이름. 없으면 힌트. */
    label: String = hint,
    /** 있으면 이걸로 초점을 옮길 수 있다. */
    focus: androidx.compose.ui.focus.FocusRequester? = null,
    /** 초점이 바뀔 때 알린다. */
    onFocus: ((Boolean) -> Unit)? = null,
    onDone: () -> Unit,
) {
    BasicTextField(
        value = value,
        onValueChange = onValue,
        singleLine = true,
        textStyle = TextStyle(color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
        cursorBrush = SolidColor(Paper.ink),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label }
            .then(if (focus == null) Modifier else Modifier.focusRequester(focus))
            .then(if (onFocus == null) Modifier else Modifier.onFocusChanged { f -> onFocus(f.isFocused) }),
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty() && pill != null) {
                    Text(
                        hint, color = Paper.ink, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(pill).padding(horizontal = 9.dp, vertical = 3.dp),
                    )
                } else if (value.isEmpty()) Text(hint, color = hintColor ?: if (soft) Paper.sub.copy(alpha = 0.8f) else Paper.ink.copy(alpha = 0.6f), fontSize = 13.sp, fontWeight = if (soft && hintColor == null) FontWeight.Normal else FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                inner()
            }
        },
    )
}

/** 항목마다 고른 합계/평균을 이 기기에 기억(2026-11-17). 열쇠는 [RecordTable.aggKey]. */
internal const val AGG_PREFS = "path_table_agg"


@Composable
internal fun CountCell(n: Int) {
    Text("총 ${n}개", color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
}

/** 합계·평균 줄 위의 진한 선(포인트). */
internal fun Modifier.sumLine(): Modifier = drawWithContent {
    drawContent()
    drawLine(Paper.sub, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.5.dp.toPx())
}

@Composable
internal fun HeadText(text: String) =
    // 분류 색 머리 위 글자는 두 모드 모두 진한 먹색(2026-11-18).
    Text(text, color = LocalHeadInk.current, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun GridCell(
    width: Dp,
    height: Dp,
    bg: Color = Color.Transparent,
    center: Boolean = false,
    end: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    label: String? = null,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier.width(width).height(height).background(bg).border(0.5.dp, LocalGrid.current)
            .then(
                when {
                    onLongClick != null -> Modifier.combinedClickable(onClick = onClick ?: {}, onLongClick = withBuzz(onLongClick))
                    onClick != null -> Modifier.clickable(onClick = onClick)
                    else -> Modifier
                },
            )
            .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
            .padding(horizontal = if (center) 0.dp else 10.dp),
        contentAlignment = when { center -> Alignment.Center; end -> Alignment.CenterEnd; else -> Alignment.CenterStart },
    ) { content() }
}

/** 체크 값 상자(2026-11-20): 네/아니요 글자 대신 어디서든 이 상자. 색만 바탕에 맞춘다. */
@Composable
internal fun CheckBoxMark(on: Boolean, fill: Color, line: Color, mark: Color, size: Dp = 18.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size / 3.6f))
            .then(if (on) Modifier.background(fill) else Modifier.border(1.5.dp, line, RoundedCornerShape(size / 3.6f)))
            .semantics { contentDescription = if (on) "체크됨" else "체크 안 됨" },
        contentAlignment = Alignment.Center,
    ) { if (on) Text("✓", color = mark, fontSize = (size.value * 0.62f).sp, fontWeight = FontWeight.Bold) }
}

@Composable
internal fun CheckMark(on: Boolean) {
    // 켜고 끌 때 채움과 ✓가 160ms에 걸쳐 들어오고 나간다(2026-11-18). ✓는 작게 시작해 커진다.
    val p = checkProgress(on)
    Box(
        Modifier.size(18.dp).clip(RoundedCornerShape(6.dp))
            .background(Paper.ink.copy(alpha = p))
            .border(1.5.dp, Paper.boxLine.copy(alpha = 1f - p), RoundedCornerShape(6.dp))
            .semantics { contentDescription = if (on) "네" else "아니요" },
        contentAlignment = Alignment.Center,
    ) {
        if (p > 0f) Text(
            "✓", color = Paper.onInk, fontSize = 11.5.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.graphicsLayer { alpha = p; scaleX = 0.6f + 0.4f * p; scaleY = 0.6f + 0.4f * p },
        )
    }
}

/**
 * 링크 고치기 창(2026-11-17, 표에서 링크 칸을 꾹, 빈 칸은 누르기). 지금 링크는 칩(× 빼기), 아래 찾기와 기록 목록(누르면 넣기/빼기). 10개까지.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable

internal fun LinkDialog(ops: TableOps) {
    val (_, row, col) = ops.linkEdit ?: return
    val b = row.visit
    val (ids0, labels0) = remember(row, col) { RecordTable.linksOf(row, col) }
    val picked = remember(row, col) { androidx.compose.runtime.mutableStateListOf<com.arch.sns.core.domain.graph.GraphBlock>().apply { addAll(ids0.mapNotNull { ops.blockOf(it) }) } }
    val labels = remember(row, col) { androidx.compose.runtime.mutableStateListOf<String>().apply { addAll(labels0) } }
    var q by remember(row, col) { mutableStateOf("") }
    val found = remember(q, picked.toList()) { ops.search(q).filter { f -> f.id != b.id } }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { ops.linkEdit = null },
        containerColor = Paper.white,
        title = { Text("‘${col.key}’ 링크", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // 지금 링크: 칩, ×로 빼기
                if (picked.isNotEmpty() || labels.isNotEmpty()) {
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        picked.toList().forEach { t ->
                            LinkChip(t.title, GraphColors.keyword(t.keyword)) { picked.remove(t) }
                        }
                        labels.toList().forEach { l -> LinkChip(l, Paper.sub) { labels.remove(l) } }
                    }
                }
                BasicTextField(
                    value = q,
                    onValueChange = { q = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Paper.ink, fontSize = 13.sp),
                    cursorBrush = SolidColor(Paper.ink),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper.chip).padding(horizontal = 12.dp, vertical = 10.dp)
                        .semantics { contentDescription = "기록 찾기" },
                    decorationBox = { inner ->
                        Box { if (q.isEmpty()) Text("기록 찾기", color = Paper.sub, fontSize = 13.sp); inner() }
                    },
                )
                Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                    found.forEach { f ->
                        val on = picked.any { it.id == f.id }
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .background(if (on) Paper.accent.copy(alpha = 0.6f) else Color.Transparent)
                                .clickable {
                                    if (on) picked.removeAll { it.id == f.id }
                                    else if (picked.size + labels.size < 10) picked += f
                                }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(8.dp).clip(androidx.compose.foundation.shape.CircleShape).background(GraphColors.keyword(f.keyword)))
                            Spacer(Modifier.width(8.dp))
                            Text(f.title, color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text("@${f.keyword}", color = Paper.sub, fontSize = 11.5.sp, maxLines = 1)
                            if (on) Text("  ✓", color = Paper.accentInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                ops.linkEdit = null
                ops.saveCell(b.id, RecordTable.withCell(b, col, RecordTable.linkField(col.key, picked.toList(), labels.toList())))
            }) { Text("저장", color = Paper.accentInk, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = { ops.linkEdit = null }) { Text("취소", color = Paper.sub) }
        },
    )
}

@Composable
internal fun LinkChip(text: String, dot: Color, onRemove: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(999.dp)).background(Paper.chip).padding(start = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).clip(androidx.compose.foundation.shape.CircleShape).background(dot))
        Spacer(Modifier.width(6.dp))
        Text(text, color = Paper.ink, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 140.dp))
        Box(
            // 보이는 ×는 그대로, 누르는 영역은 32dp(2026-11-18, 22dp는 누르기 어려웠다).
            Modifier.size(32.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable(onClick = onRemove).semantics { contentDescription = "$text 빼기" },
            contentAlignment = Alignment.Center,
        ) { Text("×", color = Paper.sub, fontSize = 13.sp) }
    }
}


@Composable
internal fun KindPill(kind: String, onOpen: (Boolean) -> Unit, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Text(
            "${kindName(kind)} ▾",
            color = Paper.accentInk,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(Paper.accent)
                .clickable { open = true; onOpen(true) }
                .padding(horizontal = 7.dp, vertical = 3.dp)
                .semantics { contentDescription = "자료형 ${kindName(kind)}, 바꾸기" },
        )
        androidx.compose.material3.DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false; onOpen(false) },
            containerColor = Paper.white,
        ) {
            RecordTable.NEW_KINDS.forEach { k ->
                androidx.compose.material3.DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(KIND_INFO[k]?.first ?: "", color = Paper.sub, fontSize = 13.sp, modifier = Modifier.width(26.dp))
                            Text(kindName(k), color = Paper.ink, fontSize = 13.sp, fontWeight = if (k == kind) FontWeight.Bold else FontWeight.Normal)
                            if (k == kind) Text("  ✓", color = Paper.accentInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    },
                    onClick = { open = false; onPick(k); onOpen(false) },
                )
            }
        }
    }
}

/** 새 항목 이름 칸 + 자료형 pill. 자료형을 고르면 이름 칸으로 초점을 돌린다. URL은 이름 없이 고리 기호. */
@Composable
internal fun NewNameCell(
    width: Dp,
    height: Dp,
    name: String,
    onName: (String) -> Unit,
    red: Boolean,
    kind: String,
    onKind: (String) -> Unit,
    onMenu: (Boolean) -> Unit,
    tone: Tone,
    onFocus: (Boolean) -> Unit,
    onDone: () -> Unit,
) {
    var on by remember { mutableStateOf(false) }
    val fr = remember { androidx.compose.ui.focus.FocusRequester() }
    Row(
        Modifier.width(width).height(height).background(if (on) TableBg else tone.add)
            .border(if (on || red) 1.5.dp else 0.5.dp, if (red) Paper.error else if (on) tone.ring else tone.grid)
            .padding(start = 10.dp, end = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            // URL 열도 이름(표제)을 받는다(2026-11-20).
                AddField(
                    value = name,
                    onValue = onName,
                    hint = "+ 새 항목",
                    hintColor = if (red) Paper.error else null,
                    soft = true,
                    label = "새 항목 이름",
                    focus = fr,
                    onFocus = { on = it; onFocus(it) },
                    onDone = onDone,
                )
        }
        KindPill(kind, onOpen = onMenu, onPick = { k -> onKind(k); runCatching { fr.requestFocus() } })
    }
}

/** 새 항목 값 칸: 체크면 눌러 켜고 끄는 상자, 아니면 글자 칸. */
@Composable
internal fun NewValueCell(width: Dp, kind: String, value: String, onValue: (String) -> Unit, tone: Tone, label: String, onFocus: (Boolean) -> Unit, onDone: () -> Unit) {
    if (kind == "check") {
        val checked = GraphWire.checkOf(value)
        Box(
            Modifier.width(width).height(RowH).background(tone.add).border(0.5.dp, tone.grid)
                .clickable { onValue(if (checked) "" else "네"); onDone() }
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) { CheckMark(checked) }
    } else {
        DraftCell(width, value, onValue, hint = "", red = false, tone = tone, label = label, onFocus = onFocus, onDone = onDone)
    }
}

/** 머리 패널 틀(2026-11-19): 흰 종이, 둥근 모서리 14dp, 안쪽 여백 14dp, 폭 240~300dp. */
@Composable
internal fun HeadPanel(expanded: Boolean, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    androidx.compose.material3.DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = Paper.white,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.widthIn(min = 240.dp, max = 300.dp),
    ) {
        androidx.compose.foundation.layout.Column(
            Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { content() }
    }
}

/**
 * 정렬(2026-12-07 다시): `가나다순`·`숫자순`·`날짜순` 한 줄만. 누르면 그 순서(↑), 다시 누르면 역순(↓).
 * 정렬 중이면 줄이 하늘빛에 오른쪽 화살표, 아래 작은 `정렬 해제`.
 */
@Composable
internal fun SortToggle(sheet: RecordTable.Sheet, key: String, kind: RecordTable.SortKind, ops: TableOps) {
    val cur = ops.sortOf(sheet)?.takeIf { it.key == key }
    val label = when (kind) {
        RecordTable.SortKind.Number -> "숫자순"
        RecordTable.SortKind.Date -> "날짜순"
        RecordTable.SortKind.Text -> "가나다순"
    }
    val on = cur != null
    androidx.compose.foundation.layout.Column {
        Row(
            Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(10.dp))
                .background(if (on) Paper.accentSoft else Color.Transparent)
                .clickable { ops.setSort(sheet, RecordTable.Sort(key, desc = cur?.desc == false)) }
                .padding(horizontal = 12.dp)
                .semantics { contentDescription = when { cur == null -> "$label 정렬하기"; cur.desc -> "$label 역순, 눌러 정순"; else -> "$label, 눌러 역순" } },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, color = if (on) Paper.accentInk else Paper.ink, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
            if (cur?.desc == true) Text("  역순", color = Paper.accentInk, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            Text(when { cur == null -> ""; cur.desc -> "↓"; else -> "↑" }, color = Paper.accentInk, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        if (on) Text(
            "정렬 해제", color = Paper.sub, fontSize = 12.sp,
            modifier = Modifier.align(Alignment.End).padding(top = 2.dp).clip(RoundedCornerShape(8.dp)).clickable { ops.setSort(sheet, null) }.padding(horizontal = 8.dp, vertical = 6.dp),
        )
    }
}

/** 거르기 칩(2026-11-19): 옵션마다 칩(고르면 옵션 색 바탕·굵게, 아니면 테두리와 색 점) + 줄 수. 거르는 중이면 `모두 보기`. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun FilterChips(key: String, counts: List<Pair<String, Int>>, def: Map<String, Any?>?, chosen: Set<String>, onChange: (Set<String>) -> Unit) {
    val opts = def?.let { GraphWire.optionsOf(it) }.orEmpty()
    androidx.compose.material3.HorizontalDivider(color = Paper.line)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("필터링", color = Paper.sub, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        Text("  하나라도 고른 줄", color = Paper.faint, fontSize = 10.5.sp)
        Spacer(Modifier.weight(1f))
        if (chosen.isNotEmpty()) Text(
            "모두 보기", color = Paper.accentInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onChange(emptySet()) }.padding(horizontal = 8.dp, vertical = 6.dp),
        )
    }
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        counts.forEach { (o, n) ->
            val on = o in chosen
            val i = opts.indexOf(o).let { if (it < 0) opts.size else it }
            val col = optionColor(def?.let { GraphWire.optionColor(it, o, i) } ?: com.arch.sns.core.domain.graph.OptionColors.defaultFor(i))
            Row(
                Modifier.height(32.dp).clip(RoundedCornerShape(999.dp))
                    .background(if (on) col else Color.Transparent)
                    .border(if (on) 1.5.dp else 1.dp, if (on) Paper.ink.copy(alpha = 0.3f) else Paper.border, RoundedCornerShape(999.dp))
                    .clickable { onChange(if (on) chosen - o else chosen + o) }
                    .padding(horizontal = 10.dp)
                    .semantics { contentDescription = "$key $o ${n}줄" + if (on) ", 고름" else "" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!on) { Box(Modifier.size(8.dp).clip(androidx.compose.foundation.shape.CircleShape).background(col)); Spacer(Modifier.width(6.dp)) }
                Text(o, color = Paper.ink, fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
                Text(" $n", color = Paper.sub, fontSize = 11.5.sp)
            }
        }
    }
}

/** 표 타이틀 머리(2026-11-19): 누르면 정렬 토글 패널(가나다 ↔ 역순). */
@Composable
internal fun TitleHead(sheet: RecordTable.Sheet, width: Dp, bg: Color) {
    val ops = LocalOps.current
    var open by remember { mutableStateOf(false) }
    val sorted = ops?.sortOf(sheet)?.takeIf { it.key == RecordTable.TITLE_SORT }
    GridCell(width, HeadH, bg, onClick = if (ops != null && !sheet.self) ({ open = true }) else null, label = "타이틀 정렬") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HeadText("타이틀")
            if (sorted != null) Text(if (sorted.desc) " ↓" else " ↑", color = LocalHeadInk.current, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        if (ops != null) HeadPanel(expanded = open, onDismiss = { open = false }) {
            SortToggle(sheet, RecordTable.TITLE_SORT, RecordTable.SortKind.Text, ops)
        }
    }
}
