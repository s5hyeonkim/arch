package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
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
import com.arch.sns.core.domain.graph.RecordPath
import com.arch.sns.core.domain.graph.RecordTable

/*
 * 표 본체: 작은 표·큰 표·이 기록 표(2026-11-17).
 */

@Composable
internal fun MiniTable(
    sheet: RecordTable.Sheet,
    onItem: (RecordPath.Group) -> Unit,
    onAgg: (String, String, String) -> Unit,
    onLink: (String) -> Unit,
    canEdit: (com.arch.sns.core.domain.graph.GraphBlock) -> Boolean,
    onSaveCell: (String, List<Map<String, Any?>>) -> Unit,
    onExpand: (() -> Unit)? = null,
) {
    // 이 기록: 회차 하나면 세로 표, 여럿이면 가로 표(회차마다 줄, 2026-11-19).
    if (sheet.self && sheet.rows.size <= 1) {
        SelfTable(sheet, onLink, canEdit, onSaveCell, onExpand = onExpand)
        return
    }
    val c = GraphColors.keyword(sheet.keyword)
    val tone = remember(c, com.arch.sns.core.designsystem.ArchPaper.dark) { Tone(c) }
    val cellEdit = rememberCellEdit("${sheet.keyword}|${sheet.self}", canEdit, onSaveCell, tone.ring)
    val hasSum = sheet.sums.any { it != null }
    androidx.compose.runtime.CompositionLocalProvider(LocalGrid provides tone.grid, LocalHeadInk provides tone.headInk) {
        Column(Modifier.tableGlass()) {
            // 제목줄(2026-11-18): 왼쪽 `@분류 N개`, 오른쪽 펼치기·접기(같은 자리에서 기호만 바뀜).
            TableCaption(
                if (sheet.self) "이 기록" else "@${sheet.keyword}",
                sheet.rows.size,
                full = false,
                onToggle = onExpand,
                sheet = sheet,
            )
            Column(Modifier.horizontalScroll(rememberScrollState())) {
                Row(Modifier.height(HeadH)) {
                    TitleHead(sheet, NumW + TitleW, tone.head)
                    sheet.columns.forEach { col -> HeadCell(sheet, col, tone.head, tone.ring) }
                }
                sheet.rows.forEachIndexed { i, r ->
                    Row(Modifier.height(RowH)) {
                        GridCell(NumW, RowH, tone.num, center = true) { Text("${i + 1}", color = Paper.sub, fontSize = 10.5.sp) }
                        TitleCell(r, onItem)
                        ValueCells(sheet, r, onLink, cellEdit)
                    }
                }
                if (hasSum) {
                    Row(Modifier.height(RowH).sumLine()) {
                        GridCell(NumW, RowH, tone.sum) {}
                        GridCell(TitleW, RowH, tone.sum) { CountCell(sheet.rows.size) }
                        SumCells(sheet, tone.sum, onAgg)
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable

internal fun OneTable(
    data: RecordTable.Sheet,
    onItem: (RecordPath.Group) -> Unit,
    onAddRow: (keyword: String, title: String, fields: List<Map<String, Any?>>) -> String?,
    @Suppress("UNUSED_PARAMETER") onAddColumn: (editId: String, keyName: String) -> Unit,
    onAgg: (String, String, String) -> Unit,
    onLink: (String) -> Unit,
    canEdit: (com.arch.sns.core.domain.graph.GraphBlock) -> Boolean,
    onSaveCell: (String, List<Map<String, Any?>>) -> Unit,
    onSaveDraft: (String, String, List<Map<String, Any?>>) -> Unit,
    modifier: Modifier,
    tableFull: Boolean = false,
    onToggleFull: (() -> Unit)? = null,
) {
    // 새 항목으로 연 열(값이 아직 없어도 이 화면에서는 보인다). 기록에 생기면 진짜 열로 바뀐다.
    val newCols = remember(data.keyword) { androidx.compose.runtime.mutableStateListOf<RecordTable.Column>() }
    val sheet = remember(data, newCols.toList()) { RecordTable.withNewColumnsOf(data, newCols) }
    val c = GraphColors.keyword(sheet.keyword)
    val tone = remember(c, com.arch.sns.core.designsystem.ArchPaper.dark) { Tone(c) }
    val hasSum = sheet.sums.any { it != null }
    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()
    val cellEdit = rememberCellEdit(sheet.keyword, canEdit, onSaveCell, tone.ring)

    // 새 줄·새 열이 진짜 줄·열이 된 뒤, 손가락이 가 있던 칸을 그 줄·열의 고치기 칸으로 잇는다: (기록 id, 항목 이름).
    var goTo by remember(data.keyword) { mutableStateOf<Pair<String, String>?>(null) }
    androidx.compose.runtime.LaunchedEffect(sheet, goTo) {
        val (id, key) = goTo ?: return@LaunchedEffect
        val row = sheet.rows.firstOrNull { r -> r.group.instances.any { it.id == id } } ?: return@LaunchedEffect
        val j = sheet.columns.indexOfFirst { it.key == key }
        if (j < 0) return@LaunchedEffect
        cellEdit.setEditing(row.visit.id to j)
        goTo = null
    }

    // ── 새 줄: 타이틀이 있으면 칸을 옮기는 즉시 기록을 만들고 바로 기록 줄로, 아래에 빈 새 줄.
    var addTitle by remember(data.keyword) { mutableStateOf("") }
    val addVals = remember(data.keyword) { androidx.compose.runtime.mutableStateMapOf<Int, String>() }
    val rowFocus = remember(data.keyword) { androidx.compose.runtime.mutableStateMapOf<Int, Boolean>() }
    var titleMissing by remember(data.keyword) { mutableStateOf(false) }
    var bad by remember(data.keyword) { mutableStateOf(setOf<Int>()) }
    /** [moveTo]는 손가락이 옮겨 간 새 줄 칸(타이틀 -1), 없으면 null. */
    val sendRow: (Int?) -> Unit = send@{ moveTo ->
        val t = addTitle.trim()
        val filled = addVals.filterValues { it.isNotBlank() }.mapValues { it.value.trim() }.toSortedMap()
        // 타이틀 없이 다른 칸만 적었으면 `새 타이틀`을 빨갛게, 보내지 않는다.
        if (t.isEmpty()) { titleMissing = filled.isNotEmpty(); return@send }
        val wrong = HashSet<Int>()
        val fields = ArrayList<Map<String, Any?>>()
        for ((j, text) in filled) {
            val f = sheet.columns.getOrNull(j)?.let { RecordTable.newField(sheet, it, text) }
            if (f == null) wrong += j else fields += f
        }
        bad = wrong
        if (wrong.isNotEmpty()) return@send
        val id = onAddRow(sheet.keyword, t, fields) ?: return@send
        val col = moveTo?.takeIf { it >= 0 }?.let { sheet.columns.getOrNull(it) }
        addTitle = ""; addVals.clear(); titleMissing = false
        if (col != null && RecordTable.writable(col)) goTo = id to col.key
    }
    // 새 줄 칸에서 나가면 한 박자 뒤(옮겨 간 칸이 정해진 뒤) 보낸다.
    var rowTick by remember(data.keyword) { mutableStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(rowTick) {
        if (rowTick == 0) return@LaunchedEffect
        sendRow(rowFocus.entries.firstOrNull { it.value }?.key)
    }

    // ── 새 열: 이름이 있으면 칸을 옮기는 즉시 진짜 열로(적은 값은 기록마다 저장), 오른쪽에 빈 새 열.
    var colName by remember(data.keyword) { mutableStateOf("") }
    val colVals = remember(data.keyword) { androidx.compose.runtime.mutableStateMapOf<String, String>() }
    val colFocus = remember(data.keyword) { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    var colMissing by remember(data.keyword) { mutableStateOf(false) }
    // 새 열 자료형(2026-11-17): 기본 텍스트, 고르지 않았으면 처음 적은 값이 숫자일 때 숫자로. 고르는 동안은 보내지 않는다.
    var colKind by remember(data.keyword) { mutableStateOf("text") }
    var kindPicked by remember(data.keyword) { mutableStateOf(false) }
    var kindMenu by remember(data.keyword) { mutableStateOf(false) }
    /** [moveTo]는 손가락이 옮겨 간 새 열 칸(줄 열쇠, 머리는 "head"), 없으면 null. */
    val sendCol: (String?) -> Unit = send@{ moveTo ->
        // URL은 이름 자동(2026-11-20). CSV만 열 이름을 받는다.
        val name = when {
            colKind == "url" -> colName.trim().ifEmpty {
                com.arch.sns.core.domain.graph.FieldDefs.nextUrlKey(sheet.columns.map { it.key } + newCols.map { it.key })
                    .also { colName = it }
            }
            else -> colName.trim()
        }
        val filled = colVals.filterValues { it.isNotBlank() }.mapValues { it.value.trim() }
        // 이름 없이 값만 적었으면 `새 항목`을 빨갛게, 보내지 않는다.
        if (name.isEmpty()) { colMissing = filled.isNotEmpty(); return@send }
        // 이름만 적고 머리에 그대로면 아직 열지 않는다.
        if (filled.isEmpty() && moveTo == "head") return@send
        // 이름만 있어도 만든다(2026-11-17): 내 기록마다 그 항목을 붙이고(값을 적은 줄은 그 값, 나머지는 빈 값) 서버로.
        val col = RecordTable.Column(name, colKind)
        if (sheet.columns.none { it.key == name }) {
            for (r in sheet.rows) {
                val b = r.visit
                if (!canEdit(b)) continue
                val f = filled[r.visit.id]?.let { RecordTable.newField(sheet, col, it) }
                    ?: com.arch.sns.core.domain.graph.GraphWire.field(name, colKind, if (colKind == "check") false else null)
                onSaveCell(b.id, RecordTable.withCell(b, col, f))
            }
        } else {
            for ((key, text) in filled) {
                val b = sheet.rows.firstOrNull { it.visit.id == key }?.visit ?: continue
                if (!canEdit(b)) continue
                val f = RecordTable.newField(sheet, col, text) ?: continue
                onSaveCell(b.id, RecordTable.withCell(b, col, f))
            }
        }
        if (sheet.columns.none { it.key == name }) newCols += col
        val target = moveTo?.takeIf { it != "head" && colKind != "check" }?.let { k -> sheet.rows.firstOrNull { it.visit.id == k }?.visit?.id }
        colName = ""; colVals.clear(); colMissing = false; colKind = "text"; kindPicked = false
        if (target != null) goTo = target to name
    }
    var colTick by remember(data.keyword) { mutableStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(colTick) {
        if (colTick == 0 || kindMenu) return@LaunchedEffect
        sendCol(colFocus.entries.firstOrNull { it.value }?.key)
    }
    // 앱이 뒤로 가면(끄기 전) 쓰던 칸에서 나와 보낸다. 화면을 떠날 때도 보낸다.
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val latestRow by androidx.compose.runtime.rememberUpdatedState(sendRow)
    val latestCol by androidx.compose.runtime.rememberUpdatedState(sendCol)
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) { focusManager.clearFocus(); latestRow(null); latestCol(null) }
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs); latestRow(null); latestCol(null) }
    }
    val newW = AddColW + 52.dp

    androidx.compose.runtime.CompositionLocalProvider(LocalGrid provides tone.grid, LocalHeadInk provides tone.headInk) {
        // 빈 곳을 누르면 쓰던 칸에서 나온다(그때 보낸다). 표는 내용만큼, 넘치면 가로·세로 스크롤.
        Box(modifier.pointerInput(Unit) { detectTapGestures { focusManager.clearFocus() } }) {
            Column(Modifier.tableGlass()) {
            TableCaption("@${sheet.keyword}", sheet.rows.size, full = tableFull, onToggle = onToggleFull, sheet = sheet)
            Row(Modifier.verticalScroll(vScroll)) {
                Column(Modifier.width(NumW + TitleW)) {
                    Row(Modifier.height(HeadH)) {
                        GridCell(NumW, HeadH, tone.head) {}
                        TitleHead(sheet, TitleW, tone.head)
                    }
                    sheet.rows.forEachIndexed { i, r ->
                        Row(Modifier.height(RowH)) {
                            GridCell(NumW, RowH, tone.num, center = true) { Text("${i + 1}", color = Paper.sub, fontSize = 10.5.sp) }
                            TitleCell(r, onItem)
                        }
                    }
                    Row(Modifier.height(RowH)) {
                        GridCell(NumW, RowH, tone.add) {}
                        DraftCell(
                            TitleW, addTitle, { addTitle = it; if (it.isNotBlank()) titleMissing = false },
                            hint = "+ 새 타이틀", red = titleMissing, tone = tone, label = "새 기록 타이틀",
                            onFocus = { rowFocus[-1] = it; if (!it) rowTick++ }, onDone = { sendRow(-1) },
                        )
                    }
                    if (hasSum) {
                        Row(Modifier.height(RowH).sumLine()) {
                            GridCell(NumW, RowH, tone.sum) {}
                            GridCell(TitleW, RowH, tone.sum) { CountCell(sheet.rows.size) }
                        }
                    }
                }
                Column(Modifier.weight(1f, fill = false).horizontalScroll(hScroll)) {
                    Row(Modifier.height(HeadH)) {
                        sheet.columns.forEach { c -> HeadCell(sheet, c, tone.head, tone.ring) }
                        NewNameCell(
                            newW, HeadH, colName, { colName = it; if (it.isNotBlank()) colMissing = false }, colMissing,
                            colKind, { k ->
                                colKind = k; kindPicked = true
                                if (k == "url") colName = com.arch.sns.core.domain.graph.FieldDefs.nextUrlKey(sheet.columns.map { it.key } + newCols.map { it.key })
                            }, { kindMenu = it },
                            tone, onFocus = { colFocus["head"] = it; if (!it) colTick++ }, onDone = { sendCol(null) },
                        )
                    }
                    sheet.rows.forEach { r ->
                        Row(Modifier.height(RowH)) {
                            ValueCells(sheet, r, onLink, cellEdit)
                            if (canEdit(r.visit)) {
                                NewValueCell(
                                    newW, colKind, colVals[r.visit.id].orEmpty(),
                                    { v ->
                                        colVals[r.visit.id] = v
                                        if (!kindPicked && colKind != "check" && v.isNotBlank()) {
                                            colKind = RecordTable.guessKind(v)
                                            // URL 짐작이면 이름 자동(2026-11-20, 빠른 기록).
                                            if (colKind == "url" && colName.isBlank()) {
                                                colName = com.arch.sns.core.domain.graph.FieldDefs.nextUrlKey(sheet.columns.map { it.key } + newCols.map { it.key })
                                            }
                                        }
                                    },
                                    tone, "${r.visit.title} 새 항목 값",
                                    onFocus = { colFocus[r.visit.id] = it; if (!it) colTick++ },
                                    onDone = { if (colKind == "check") colTick++ else sendCol(r.visit.id) },
                                )
                            } else GridCell(newW, RowH, tone.add) {}
                        }
                    }
                    Row(Modifier.height(RowH)) {
                        sheet.columns.forEachIndexed { j, c ->
                            if (!RecordTable.writable(c)) GridCell(widthOf(c), RowH, tone.add) {}
                            else DraftCell(
                                widthOf(c), addVals[j].orEmpty(), { addVals[j] = it; if (j in bad) bad = bad - j },
                                hint = "", red = j in bad, tone = tone, label = "새 기록 ${c.key}",
                                onFocus = { rowFocus[j] = it; if (!it) rowTick++ }, onDone = { sendRow(j) },
                            )
                        }
                        GridCell(newW, RowH, tone.add) {}
                    }
                    if (hasSum) {
                        Row(Modifier.height(RowH).sumLine()) {
                            SumCells(sheet, tone.sum, onAgg)
                            GridCell(newW, RowH, tone.sum) {}
                        }
                    }
                }
            }
            }
            // 펼치기·접기는 표 위 분류 칩 줄 오른쪽으로 옮김(2026-11-18, PathTable의 TableExpandPill). 표 칸을 가리지 않게.
        }
    }
}

/** 표 머리 오른쪽 전체보기 칸 폭. */
internal val TableFullW = 28.dp

@Composable
internal fun TableFullButton(full: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, open: Boolean = false) {
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(
        modifier
            .size(24.dp)
            .pressScale(src)
            .clip(RoundedCornerShape(6.dp))
            .pressClick(src, onClick = onClick)
            .semantics { contentDescription = if (open) "이 표 전체보기" else if (full) "표 접기" else "표 펼치기" },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.Icon(
            // 여러 표 중 하나를 전체로 여는 기호는 열기(대각선 두 화살표, 2026-11-18), 한 표를 위아래로 넓히는 것은 펼치기·접기.
            if (open) GraphIcons.OpenFull else if (full) GraphIcons.Fold else GraphIcons.Unfold,
            contentDescription = null,
            tint = LocalHeadInk.current.copy(alpha = 0.8f),
            modifier = Modifier.size(16.dp),
        )
    }
}

/**
 * 표 펼치기·접기 알약(2026-11-18): 분류 칩 줄 오른쪽 끝(펼친 동안은 그 자리에 `접기`만). 밤하늘 위 유리 알약.
 * 예전에는 표 머리 줄 오른쪽 위에 겹쳐 새 열 머리를 가렸다.
 */
@Composable
internal fun TableExpandPill(full: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Row(
        modifier.pressScale(src).height(30.dp).clip(RoundedCornerShape(999.dp))
            .background(Glass.copy(alpha = 0.12f))
            .border(1.dp, Glass.copy(alpha = 0.24f), RoundedCornerShape(999.dp))
            .pressClick(src, onClick = onClick)
            .padding(start = 8.dp, end = 11.dp)
            .semantics { contentDescription = if (full) "표 접기" else "표 펼치기" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Icon(if (full) GraphIcons.Fold else GraphIcons.Unfold, contentDescription = null, tint = GraphColors.label, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(if (full) "접기" else "펼치기", color = GraphColors.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** 새 줄·새 열의 칸: 흐린 [hint], 쓰는 동안 원자 색 테두리, [red]면 빨간 테두리와 빨간 힌트. */
@Composable

internal fun SelfTable(
    sheet: RecordTable.Sheet,
    onLink: (String) -> Unit,
    canEdit: (com.arch.sns.core.domain.graph.GraphBlock) -> Boolean,
    onSaveCell: (String, List<Map<String, Any?>>) -> Unit,
    /** 이 기록 표도 펼치기·접기(2026-11-18). [full]이면 접기 기호. */
    onExpand: (() -> Unit)? = null,
    full: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val r = sheet.rows.firstOrNull() ?: return
    val b = r.visit
    val c = GraphColors.keyword(sheet.keyword)
    val tone = remember(c, com.arch.sns.core.designsystem.ArchPaper.dark) { Tone(c) }
    val cellEdit = rememberCellEdit("${sheet.keyword}|self", canEdit, onSaveCell, tone.ring)
    val ops = LocalOps.current
    val mine = canEdit(b)
    // 새 항목 줄: 이름과 값을 적고 줄 밖으로 나가면(또는 완료) 저장.
    var name by remember(b.id) { mutableStateOf("") }
    var value by remember(b.id) { mutableStateOf("") }
    var nameMissing by remember(b.id) { mutableStateOf(false) }
    // 자료형: 기본 텍스트, 고르지 않았으면 숫자를 적을 때 숫자로. 고르는 동안은 보내지 않는다.
    var kind by remember(b.id) { mutableStateOf("text") }
    var picked by remember(b.id) { mutableStateOf(false) }
    var menu by remember(b.id) { mutableStateOf(false) }
    val focus = remember(b.id) { androidx.compose.runtime.mutableStateMapOf<Int, Boolean>() }
    val send: () -> Unit = send@{
        // URL은 이름 자동(2026-11-20).
        val n = when {
            kind == "url" -> name.trim().ifEmpty {
                com.arch.sns.core.domain.graph.FieldDefs.nextUrlKey(sheet.columns.map { it.key }).also { name = it }
            }
            else -> name.trim()
        }
        val v = value.trim()
        if (n.isEmpty()) { nameMissing = v.isNotEmpty(); return@send }
        // 이름만 있어도 만든다(2026-11-17): 값이 없으면 빈 값으로.
        val col = RecordTable.Column(n, kind)
        val f = if (v.isEmpty()) com.arch.sns.core.domain.graph.GraphWire.field(n, kind, if (kind == "check") false else null)
            else RecordTable.newField(sheet, col, v) ?: return@send
        onSaveCell(b.id, RecordTable.withCell(b, col, f))
        name = ""; value = ""; nameMissing = false; kind = "text"; picked = false
    }
    var tick by remember(b.id) { mutableStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(tick) { if (tick > 0 && !menu && focus.values.none { it }) send() }

    androidx.compose.runtime.CompositionLocalProvider(LocalGrid provides tone.grid, LocalHeadInk provides tone.headInk) {
        Column(modifier.width(KeyW + ValW).tableGlass()) {
            TableCaption("이 기록", null, full = full, onToggle = onExpand)
            // 머리: `@분류 타이틀`. 꾹 누르면(내 기록) 이름 바꾸기·지우기.
            if (ops != null && ops.renameRow == r.group.key) {
                EditCell(
                    KeyW + ValW, b.title, tone.ring, "${b.title} 타이틀 바꾸기", height = HeadH,
                    onDone = { t -> val n = t.trim(); if (n.isEmpty()) false else { if (n != b.title) ops.rename(r.group, n); ops.renameRow = null; true } },
                    onCancel = { ops.renameRow = null },
                )
            } else {
                Box(
                    Modifier.width(KeyW + ValW).height(HeadH).background(tone.head).border(0.5.dp, tone.grid)
                        .then(if (mine && ops != null) Modifier.combinedClickable(onClick = {}, onLongClick = withBuzz { ops.rowMenu = r.group.key }) else Modifier)
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        // 분류 색 머리 위 글자는 두 모드 모두 진한 먹색(2026-11-18, 다크에서 흰 글자가 밝은 칸 위에 놓였다).
                        Text("@${sheet.keyword}", color = tone.headInk.copy(alpha = 0.75f), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Spacer(Modifier.width(8.dp))
                        Text(b.title, color = tone.headInk, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    }
                    if (ops != null) {
                        androidx.compose.material3.DropdownMenu(expanded = ops.rowMenu == r.group.key, onDismissRequest = { ops.rowMenu = null }, containerColor = Paper.white) {
                            androidx.compose.material3.DropdownMenuItem(text = { Text("이름 바꾸기", color = Paper.ink) }, onClick = { ops.rowMenu = null; ops.renameRow = r.group.key })
                            androidx.compose.material3.DropdownMenuItem(text = { Text("지우기", color = Paper.error) }, onClick = { ops.rowMenu = null; ops.deleteRow(b.id) })
                        }
                    }
                }
            }
            sheet.columns.forEachIndexed { j, col ->
                Row(Modifier.height(RowH)) {
                    HeadCell(sheet, col, tone.num, tone.ring, width = KeyW, height = RowH)
                    ValueCell(sheet, r, j, onLink, cellEdit, ValW)
                }
            }
            if (mine) {
                Row(Modifier.height(RowH)) {
                    NewNameCell(
                        KeyW, RowH, name, { name = it; if (it.isNotBlank()) nameMissing = false }, nameMissing,
                        kind, { k ->
                            kind = k; picked = true
                            if (k == "url") name = com.arch.sns.core.domain.graph.FieldDefs.nextUrlKey(sheet.columns.map { it.key })
                        }, { menu = it },
                        tone, onFocus = { focus[0] = it; if (!it) tick++ }, onDone = send,
                    )
                    NewValueCell(
                        ValW, kind, value, { v ->
                            value = v
                            if (!picked && kind != "check" && v.isNotBlank()) {
                                kind = RecordTable.guessKind(v)
                                if (kind == "url" && name.isBlank()) {
                                    name = com.arch.sns.core.domain.graph.FieldDefs.nextUrlKey(sheet.columns.map { it.key })
                                }
                            }
                        },
                        tone, "새 항목 값",
                        onFocus = { focus[1] = it; if (!it) tick++ }, onDone = { if (kind == "check") tick++ else send() },
                    )
                }
            }
        }
    }
}



/**
 * 표 제목줄(2026-11-18): 표 유리 판 맨 위 얇은 줄. 왼쪽 이름(`@맛집`)과 흐린 개수, 오른쪽 펼치기·접기 토글.
 * 펼치기와 접기는 **같은 자리**에서 기호만 바뀐다(열기 ⤢ / 닫기 ⤡). [onToggle]이 없으면 토글 없음.
 */
@Composable
internal fun TableCaption(label: String, count: Int?, full: Boolean, onToggle: (() -> Unit)?, sheet: RecordTable.Sheet? = null) {
    val ops = LocalOps.current
    val hiddenCols = if (ops != null && sheet != null) ops.hiddenOf(sheet) else emptyList()
    var hideMenu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().height(32.dp).padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (count != null) Text("  ${count}개", color = Paper.faint, fontSize = 11.5.sp, maxLines = 1)
        Spacer(Modifier.weight(1f))
        // 숨긴 열이 있으면 `숨긴 열 N ▾`: 체크 상자 목록(2026-11-19).
        if (hiddenCols.isNotEmpty() && ops != null && sheet != null) {
            Box {
                Row(
                    Modifier.height(32.dp).clip(RoundedCornerShape(999.dp)).clickable { hideMenu = true }.padding(horizontal = 8.dp)
                        .semantics { contentDescription = "숨긴 열 ${hiddenCols.size}개, 다시 보이기" },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Icon(GraphIcons.EyeOff, contentDescription = null, tint = Paper.sub, modifier = Modifier.size(14.dp))
                    Text(" 숨긴 열 ${hiddenCols.size} ▾", color = Paper.sub, fontSize = 11.5.sp, maxLines = 1)
                }
                // 숨긴 열을 체크 상자로(2026-11-19): 체크 = 숨김. 해제하면 그 자리에서 바로 보이고, 다시 체크하면 숨긴다.
                // 메뉴를 연 때의 목록을 그대로 두어 해제한 줄도 사라지지 않는다.
                var listed by remember { mutableStateOf(emptyList<String>()) }
                androidx.compose.runtime.LaunchedEffect(hideMenu) { if (hideMenu) listed = hiddenCols }
                androidx.compose.material3.DropdownMenu(expanded = hideMenu, onDismissRequest = { hideMenu = false }) {
                    Text("숨긴 열", color = Paper.sub, fontSize = 11.5.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                    listed.forEach { k ->
                        val hiddenNow = k in hiddenCols
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(k, fontSize = 13.sp, color = if (hiddenNow) Paper.ink else Paper.sub) },
                            leadingIcon = { CheckMark(hiddenNow) },
                            onClick = { if (hiddenNow) ops.showCol(sheet, k) else ops.hideCol(sheet, k) },
                            modifier = Modifier.semantics { contentDescription = if (hiddenNow) "$k 숨김, 눌러 보이기" else "$k 보임, 눌러 숨기기" },
                        )
                    }
                    if (listed.size > 1) {
                        androidx.compose.material3.HorizontalDivider(color = Paper.line)
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("모두 보이기", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Paper.accentInk) },
                            onClick = { hideMenu = false; ops.showCol(sheet, null) },
                        )
                    }
                }
            }
        }
        if (onToggle != null) {
            val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            Box(
                Modifier.size(32.dp).pressScale(src).clip(RoundedCornerShape(12.dp)).pressClick(src, onClick = onToggle)
                    .semantics { contentDescription = if (full) "표 접기" else "표 펼치기" },
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.material3.Icon(
                    if (full) GraphIcons.CloseFull else GraphIcons.OpenFull, contentDescription = null,
                    tint = Paper.ink.copy(alpha = 0.75f), modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
