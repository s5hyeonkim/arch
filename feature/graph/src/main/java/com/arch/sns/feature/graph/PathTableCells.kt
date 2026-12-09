package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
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
import com.arch.sns.core.domain.graph.RecordDetail
import com.arch.sns.core.domain.graph.RecordPath
import com.arch.sns.core.domain.graph.RecordTable

/*
 * 표 칸·칩·링크 창(2026-11-17).
 */

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun HeadCell(
    sheet: RecordTable.Sheet,
    c: RecordTable.Column,
    bg: Color,
    ring: Color,
    width: Dp = widthOf(c),
    height: Dp = HeadH,
) {
    val ops = LocalOps.current
    val here = sheetKey(sheet) to c.key
    val colAt = sheet.columns.indexOf(c)
    val lastCol = sheet.columns.indexOfLast { it.kind != RecordTable.NEW_KIND }
    val can = ops != null && c.kind != RecordTable.BACK_KIND && ops.owners(sheet, c).isNotEmpty()
    // 꾹 누르면 그 자리에서 이름 칸 + 자료형 드롭박스 + 지우기(2026-11-17).
    if (ops != null && ops.renameCol == here) {
        HeadEditCell(
            maxOf(width, 270.dp), height, c.key, c.kind, kindEditable = c.kind in RecordTable.NEW_KINDS || c.kind == RecordTable.NEW_KIND, ring = ring,
            otherKeys = sheet.columns.map { it.key }.filter { it != c.key },
            onDone = { t, k ->
                val n = t.trim()
                when {
                    n.isEmpty() -> false
                    n != c.key && sheet.columns.any { it.key == n } -> false
                    else -> { ops.applyColumnEdit(sheet, c, n, k); ops.renameCol = null; true }
                }
            },
            onCancel = { ops.renameCol = null },
            onDelete = { ops.renameCol = null; ops.dropCol = sheet to c },
            onHide = { ops.renameCol = null; ops.hideCol(sheet, c.key) },
            // 열 옮기기(2026-11-19): 고치는 칸은 그대로 열어 둔 채 옆으로.
            onLeft = if (colAt > 0) ({ ops.moveCol(sheet, c.key, -1) }) else null,
            onRight = if (colAt in 0 until lastCol) ({ ops.moveCol(sheet, c.key, 1) }) else null,
        )
        return
    }
    // 고칠 수 없는 열(남의 기록, 링크 열)도 꾹 → `열 숨기기`만(2026-11-19).
    var hideMenu by remember { mutableStateOf(false) }
    // 머리 탭(2026-11-19): 정렬 메뉴, 선택 열이면 그 아래 거르기. 정렬 중이면 ↑↓, 거르는 중이면 거르기 기호.
    val menuCol = ops != null && !sheet.self && c.kind !in setOf("block", RecordTable.BACK_KIND, RecordTable.NEW_KIND)
    // 거르기 칩: 선택 열과 리스트 열(2026-11-30).
    val choiceCol = menuCol && c.kind in RecordTable.filterKinds
    var filterMenu by remember { mutableStateOf(false) }
    // 옵션 고치기 창(12-09): (칸 정의, 표에 나온 옵션).
    var optionEdit by remember { mutableStateOf<Pair<Map<String, Any?>?, List<String>>?>(null) }
    val active = if (choiceCol) ops.filterOf(sheet)?.takeIf { it.key == c.key } else null
    val sorted = if (menuCol) ops.sortOf(sheet)?.takeIf { it.key == c.key } else null
    val tap: () -> Unit = if (menuCol) ({ filterMenu = true }) else ({})
    Box(
        Modifier.width(width).height(height).background(bg).border(0.5.dp, LocalGrid.current)
            .then(
                when {
                    can -> Modifier.combinedClickable(onClick = tap, onLongClick = withBuzz { ops.renameCol = here })
                    ops != null -> Modifier.combinedClickable(onClick = tap, onLongClick = withBuzz { hideMenu = true })
                    else -> Modifier
                },
            )
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        when (c.kind) {
            // 링크 열: 고리 + 이름. 상대만 건 열(BACK)은 이름 비움(2026-11-23).
            "block", RecordTable.BACK_KIND -> Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Icon(GraphIcons.Link, contentDescription = null, tint = Paper.ink.copy(alpha = 0.75f), modifier = Modifier.size(14.dp))
                if (c.kind != RecordTable.BACK_KIND) {
                    Spacer(Modifier.width(4.dp))
                    Text(
                        c.key, color = LocalHeadInk.current, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }
            // URL 열(2026-11-20): 머리도 고리 기호(자동 키 URL·URL2는 CSV·구분용).
            "url" -> Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Icon(GraphIcons.Link, contentDescription = null, tint = Paper.ink.copy(alpha = 0.75f), modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                HeadText(c.key)
            }
            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f, fill = false)) { HeadText(c.key) }
                if (sorted != null) Text(if (sorted.desc) " ↓" else " ↑", color = LocalHeadInk.current, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (active != null) {
                    Spacer(Modifier.width(4.dp))
                    androidx.compose.material3.Icon(GraphIcons.Filter, contentDescription = "필터링 중", tint = LocalHeadInk.current, modifier = Modifier.size(14.dp))
                    Text(" ${active.values.size}", color = LocalHeadInk.current, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                } else if (choiceCol) Text(" ▾", color = LocalHeadInk.current.copy(alpha = 0.6f), fontSize = 10.5.sp)
            }
        }
        optionEdit?.let { (def, used) ->
            OptionEditDialog(c.key, def, used, onDismiss = { optionEdit = null }) { rows -> optionEdit = null; ops?.editOptions(sheet, c, rows) }
        }
        // 머리 패널(2026-11-19 다시): 위 정렬 토글, 선택 열이면 아래 거르기 칩. 모두 바로 반영, 패널은 열린 채.
        if (menuCol) {
            HeadPanel(expanded = filterMenu, onDismiss = { filterMenu = false }) {
                SortToggle(sheet, c.key, if (choiceCol) RecordTable.SortKind.Text else RecordTable.sortKind(c.kind), ops)
                if (choiceCol) {
                    val counts = ops.choiceCounts[hideKey(sheet)]?.get(c.key).orEmpty()
                    val owner = sheet.rows.firstOrNull { r -> r.group.latest.wire.any { it["key"] == c.key } }?.group?.latest
                    val def = owner?.let { com.arch.sns.core.domain.graph.ScopeFields.defFor(it, c.key) { id -> ops.blockOf(id) } }
                    FilterChips(c.key, counts, def, active?.values.orEmpty()) { next -> ops.setFilter(sheet, if (next.isEmpty()) null else RecordTable.ChoiceFilter(c.key, next)) }
                    // 옵션 고치기(12-09): 자료형 관리 화면 대신 여기서. 내 기록이 있을 때만.
                    if (can && c.kind in com.arch.sns.core.domain.graph.ScopeFields.choiceKinds) {
                        androidx.compose.material3.HorizontalDivider(color = Paper.line)
                        Row(
                            Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(10.dp))
                                .clickable { filterMenu = false; optionEdit = def to counts.map { it.first } }
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("옵션 고치기", color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.weight(1f))
                            Text("›", color = Paper.sub, fontSize = 16.sp)
                        }
                    }
                }
            }
        }
        if (ops != null && !can) {
            androidx.compose.material3.DropdownMenu(expanded = hideMenu, onDismissRequest = { hideMenu = false }) {
                if (colAt > 0) androidx.compose.material3.DropdownMenuItem(
                    text = { Text("왼쪽으로 옮기기", fontSize = 13.sp) },
                    leadingIcon = { androidx.compose.material3.Icon(GraphIcons.ChevronLeft, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    onClick = { hideMenu = false; ops.moveCol(sheet, c.key, -1) },
                )
                if (colAt in 0 until lastCol) androidx.compose.material3.DropdownMenuItem(
                    text = { Text("오른쪽으로 옮기기", fontSize = 13.sp) },
                    leadingIcon = { androidx.compose.material3.Icon(GraphIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    onClick = { hideMenu = false; ops.moveCol(sheet, c.key, 1) },
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("열 숨기기", fontSize = 13.sp) },
                    leadingIcon = { androidx.compose.material3.Icon(GraphIcons.EyeOff, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    onClick = { hideMenu = false; ops.hideCol(sheet, c.key) },
                )
            }
        }
    }
}

/** 열 머리 고치기: 이름 칸 + 자료형 pill + 휴지통. 완료나 밖을 누르면 [onDone](받아들이면 true), 자료형을 고르는 동안은 기다린다. URL은 이름 칸 없이 자동 키. */
@Composable
internal fun HeadEditCell(
    width: Dp,
    height: Dp,
    name0: String,
    kind0: String,
    kindEditable: Boolean,
    ring: Color,
    onDone: (String, String) -> Boolean,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    /** 열 숨기기(2026-11-19). 없으면 버튼 없음. */
    onHide: (() -> Unit)? = null,
    /** 열 왼쪽·오른쪽으로(2026-11-19). 끝이면 null(흐리게). */
    onLeft: (() -> Unit)? = null,
    onRight: (() -> Unit)? = null,
    /** URL 자동 이름용: 이 열을 뺀 다른 열 이름. */
    otherKeys: List<String> = emptyList(),
) {
    var tfv by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(name0, androidx.compose.ui.text.TextRange(name0.length))) }
    var kind by remember { mutableStateOf(if (kind0 == RecordTable.NEW_KIND) "text" else kind0) }
    var menu by remember { mutableStateOf(false) }
    var wrong by remember { mutableStateOf(false) }
    var had by remember { mutableStateOf(false) }
    var closed by remember { mutableStateOf(false) }
    val fr = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
    fun commit(): Boolean = onDone(if (kind == "url") tfv.text.ifBlank { com.arch.sns.core.domain.graph.FieldDefs.nextUrlKey(otherKeys) } else tfv.text, kind)
    Row(
        Modifier.width(width).height(height).background(TableBg).border(1.5.dp, if (wrong) Paper.error else ring).padding(start = 10.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // URL 열도 이름(표제)을 받는다(2026-11-20). 비우면 URL·URL2.
        run {
            BasicTextField(
                value = tfv,
                onValueChange = { tfv = it; wrong = false },
                singleLine = true,
                textStyle = TextStyle(color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                cursorBrush = SolidColor(Paper.ink),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (!closed) { if (commit()) closed = true else wrong = true } }),
                modifier = Modifier.weight(1f).focusRequester(fr)
                    .onFocusChanged { f ->
                        if (had && !f.isFocused && !menu && !closed) {
                            closed = true
                            if (!commit()) onCancel()
                        }
                        had = f.isFocused
                    }
                    .semantics { contentDescription = "항목 이름" },
            )
        }
        if (kindEditable) {
            KindPill(kind, onOpen = { menu = it }, onPick = { k ->
                kind = k
                if (k == "url") {
                    val auto = com.arch.sns.core.domain.graph.FieldDefs.nextUrlKey(otherKeys)
                    tfv = androidx.compose.ui.text.input.TextFieldValue(auto, androidx.compose.ui.text.TextRange(auto.length))
                }
                runCatching { fr.requestFocus() }
            })
        } else {
            Text(kindName(kind), color = Paper.sub, fontSize = 10.5.sp, maxLines = 1)
        }
        // ‹ › 열 옮기기: 누른 뒤 이름 칸 초점을 다시 잡아 고치는 칸이 닫히지 않게.
        listOf(Triple(GraphIcons.ChevronLeft, "열 왼쪽으로", onLeft), Triple(GraphIcons.ChevronRight, "열 오른쪽으로", onRight)).forEach { (icon, label, act) ->
            Box(
                Modifier.size(30.dp).clip(androidx.compose.foundation.shape.CircleShape)
                    .clickable(enabled = act != null) { act?.invoke(); runCatching { fr.requestFocus() } }
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) { androidx.compose.material3.Icon(icon, contentDescription = null, tint = Paper.sub.copy(alpha = if (act != null) 1f else 0.3f), modifier = Modifier.size(18.dp)) }
        }
        if (onHide != null) Box(
            Modifier.size(30.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable { closed = true; onHide() }
                .semantics { contentDescription = "열 숨기기" },
            contentAlignment = Alignment.Center,
        ) { androidx.compose.material3.Icon(GraphIcons.EyeOff, contentDescription = null, tint = Paper.sub, modifier = Modifier.size(16.dp)) }
        Box(
            Modifier.size(30.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable { closed = true; onDelete() }
                .semantics { contentDescription = "항목 지우기" },
            contentAlignment = Alignment.Center,
        ) { androidx.compose.material3.Icon(GraphIcons.Trash, contentDescription = null, tint = Paper.error, modifier = Modifier.size(16.dp)) }
    }
}

/** 표 위 분류 칩 하나. 고른 칩은 빛줄기가 지나가고, 나머지는 분류 색이 숨 쉬듯. [mark]는 드롭박스 표시(▾). */
@Composable
internal fun TableChip(i: Int, k: String?, label: String, count: Int, on: Boolean, glitter: Float, mark: String? = null, onClick: () -> Unit) {
    val c = if (k == null) GraphColors.label else GraphColors.keyword(k)
    val pulse = 0.5f + 0.5f * kotlin.math.sin((glitter + i * 0.31f) * 2f * Math.PI.toFloat())
    // 빛줄기 자리: 칩 왼쪽 밖에서 오른쪽 밖으로.
    val shine = -0.25f + 1.5f * glitter
    val light = androidx.compose.ui.graphics.lerp(c, Color.White, 0.75f)
    // 안 고른 칩(2026-11-19 우중충함 고침): 회색 글자 대신 분류 색을 밝힌 글자, 바탕·테두리도 더 진하게.
    val idleInk = androidx.compose.ui.graphics.lerp(c, Color.White, 0.35f)
    val pill = RoundedCornerShape(999.dp)
    Row(
        Modifier.clip(pill)
            .then(
                if (on) Modifier.background(
                    Brush.horizontalGradient(
                        0f to c,
                        (shine - 0.18f).coerceIn(0f, 1f) to c,
                        shine.coerceIn(0f, 1f) to light,
                        (shine + 0.18f).coerceIn(0f, 1f) to c,
                        1f to c,
                    ),
                ).border(1.dp, Color.White.copy(alpha = 0.55f), pill)
                else Modifier.background(
                    Brush.verticalGradient(listOf(c.copy(alpha = 0.24f + 0.10f * pulse), c.copy(alpha = 0.12f + 0.08f * pulse))),
                ).border(1.dp, c.copy(alpha = 0.50f + 0.30f * pulse), pill),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp)
            .then(if (mark != null) Modifier.semantics { contentDescription = "분류 고르기, 지금 $label" } else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = if (on) Paper.onKeyword else idleInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(" $count", color = if (on) Paper.onKeyword.copy(alpha = 0.75f) else idleInk.copy(alpha = 0.75f), fontSize = 11.5.sp)
        // ▾는 고른 칩(밝은 분류 색) 위라 늘 먹색(다크에서 Paper.ink는 밝은 글자라 안 보였다).
        if (mark != null) Text("  $mark", color = Paper.onKeyword.copy(alpha = 0.7f), fontSize = 11.5.sp)
    }
}

/** 왼쪽에서 오른쪽으로 놓다가 폭이 모자라면 다음 줄로. */
@Composable
internal fun Flow(gap: Dp, modifier: Modifier, content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content, modifier) { ms, cs ->
        val g = gap.roundToPx()
        val ps = ms.map { it.measure(cs.copy(minWidth = 0, minHeight = 0)) }
        val at = ArrayList<Pair<Int, Int>>(ps.size)
        var x = 0
        var y = 0
        var rowH = 0
        for (p in ps) {
            if (x > 0 && x + p.width > cs.maxWidth) {
                x = 0
                y += rowH + g
                rowH = 0
            }
            at += x to y
            x += p.width + g
            rowH = maxOf(rowH, p.height)
        }
        layout(cs.maxWidth, y + rowH) { ps.forEachIndexed { i, p -> p.place(at[i].first, at[i].second) } }
    }
}

/** 전체에서 쓰는 표 하나: 제 크기대로. 화면보다 넓으면 그 표만 가로 스크롤. 1행 1열에 분류. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable

internal fun TitleCell(r: RecordTable.Row, onItem: (RecordPath.Group) -> Unit) {
    val ops = LocalOps.current
    val key = r.group.key
    val b = r.visit
    val many = r.group.instances.size > 1
    // 이름 바꾸기 중이면 그 자리에서 고친다(2026-11-17).
    if (ops != null && ops.renameRow == key) {
        EditCell(
            TitleW, b.title, Paper.accentInk, "${b.title} 타이틀 바꾸기",
            onDone = { t ->
                val n = t.trim()
                if (n.isEmpty()) false else { if (n != b.title) ops.rename(r.group, n); ops.renameRow = null; true }
            },
            onCancel = { ops.renameRow = null },
        )
        return
    }
    val can = ops?.canEdit?.invoke(b) == true
    // 회차 줄이면 그 회차로 들어간다(2026-11-19).
    val go = RecordPath.Group(listOf(b), maxOf(b.updatedAt, b.createdAt))
    GridCell(TitleW, RowH, CellBg) {
        // 누르면 그 기록으로, 꾹 누르면(내 기록) 이름 바꾸기·지우기.
        Box(
            Modifier.fillMaxWidth().height(RowH)
                .combinedClickable(onClick = { onItem(go) }, onLongClick = if (can) ({ ops.rowMenu = key }) else null)
                .semantics { contentDescription = if (many) "${b.title} ${RecordDetail.shortDate(b.createdAt)} 회차로" else "${b.title} 기록으로" }
                .padding(end = 4.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Column {
                Text(b.title, color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                // 같은 기록이 여럿이면 날짜로 회차를 가른다(2026-11-19).
                if (many) {
                    Text(
                        RecordDetail.shortDate(b.createdAt),
                        color = Paper.sub,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                    )
                }
            }
            if (ops != null) {
                androidx.compose.material3.DropdownMenu(expanded = ops.rowMenu == key, onDismissRequest = { ops.rowMenu = null }, containerColor = Paper.white) {
                    androidx.compose.material3.DropdownMenuItem(text = { Text("이름 바꾸기", color = Paper.ink) }, onClick = { ops.rowMenu = null; ops.renameRow = key })
                    androidx.compose.material3.DropdownMenuItem(text = { Text("지우기", color = Paper.error) }, onClick = { ops.rowMenu = null; ops.deleteRow(b.id) })
                }
            }
        }
    }
}

@Composable
internal fun ValueCells(sheet: RecordTable.Sheet, r: RecordTable.Row, onLink: (String) -> Unit, edit: CellEdit? = null) {
    sheet.columns.indices.forEach { j -> ValueCell(sheet, r, j, onLink, edit) }
}

/** 칸 하나(가로 표의 칸, 세로 표의 값 칸). [width]가 없으면 열 폭. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun ValueCell(sheet: RecordTable.Sheet, r: RecordTable.Row, j: Int, onLink: (String) -> Unit, edit: CellEdit?, width: Dp? = null) {
    run {
        val c = sheet.columns[j]
        val w = width ?: widthOf(c)
        val cell = r.cells[j]
        val check = cell?.check
        val b = r.visit
        val here = r.visit.id to j
        // 내 기록의 글자로 적는 칸과 체크 칸은 눌러 고친다(2026-11-17). 링크는 눌러 그 기록으로.
        val editable = edit != null && cell?.links.isNullOrEmpty() && (RecordTable.writable(c) || c.kind == "check") && edit.canEdit(b)
        if (edit != null && edit.editing == here) {
            EditCell(
                w, RecordTable.editText(r, c), edit.ring, "${b.title} ${c.key} 고치기",
                onDone = { t ->
                    when {
                        t.trim() == RecordTable.editText(r, c).trim() -> { edit.setEditing(null); true }
                        t.isBlank() -> { edit.save(b.id, RecordTable.withCell(b, c, null)); edit.setEditing(null); true }
                        else -> RecordTable.newField(sheet, c, t)?.let { f -> edit.save(b.id, RecordTable.withCell(b, c, f)); edit.setEditing(null); true } ?: false
                    }
                },
                onCancel = { edit.setEditing(null) },
            )
            return@run
        }
        // 링크 칸(내 기록): 빈 칸은 눌러, 링크가 있으면 꾹 눌러 링크 고치기 창(2026-11-17). 링크 글자를 누르면 그 기록으로.
        val ops = LocalOps.current
        val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
        val uri = androidx.compose.ui.platform.LocalUriHandler.current
        val linkOpen: (() -> Unit)? = if (c.kind == "block" && ops != null && ops.canEdit(b)) ({ ops.linkEdit = Triple(sheet, r, c) }) else null
        val urlRaw = if (c.kind == "url") (b.wire.firstOrNull { it["key"] == c.key }?.get("value") as? String)?.trim()?.takeIf { it.isNotEmpty() } else null
        val tap: (() -> Unit)? = when {
            linkOpen != null && cell == null -> linkOpen
            c.kind == "url" && urlRaw != null -> ({ if (ops != null) ops.askUrl = urlRaw else runCatching { uri.openUri(urlRaw) } })
            c.kind == "url" && editable && cell == null -> ({ edit.setEditing(here) })
            !editable -> null
            c.kind == "check" -> ({
                val on = RecordTable.toggledCheck(r, c)
                haptic.performHapticFeedback(if (GraphWire.checkOf(on["value"])) androidx.compose.ui.hapticfeedback.HapticFeedbackType.ToggleOn else androidx.compose.ui.hapticfeedback.HapticFeedbackType.ToggleOff)
                edit.save(b.id, RecordTable.withCell(b, c, on))
            })
            else -> ({ edit.setEditing(here) })
        }
        val longTap: (() -> Unit)? = when {
            cell != null && linkOpen != null -> linkOpen
            c.kind == "url" && editable -> ({ edit.setEditing(here) })
            else -> null
        }
        // 값 칸 정렬 통일: 자료형과 관계없이 왼쪽(2026-11-24).
        GridCell(
            w, RowH, CellBg, onClick = tap,
            onLongClick = longTap,
            label = if (tap != null || longTap != null) "${b.title} ${c.key} 고치기" else null,
        ) {
            when {
                cell == null -> Unit
                check != null -> CheckMark(check)
                // URL(2026-11-20): 호스트 아이콘만. 누르면 열기, 꾹이면 고치기.
                c.kind == "url" && urlRaw != null -> UrlHostIcon(urlRaw, {}, size = 18, clickable = false)
                // 링크: 하늘색 밑줄 글씨, 누르면 첫 기록으로(이어진 기록이 없는 글자 링크는 그냥 글씨).
                cell.links.isNotEmpty() -> Text(
                    cell.text,
                    color = Paper.accentInk,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { onLink(cell.links.first()) }
                        .padding(vertical = 6.dp)
                        .semantics { contentDescription = "${c.key} ${cell.text} 기록으로" },
                )
                // 선택 칸(2026-11-19): 옵션 색 칩. 색은 이 기록이나 가장 가까운 조상의 정의에서.
                c.kind in com.arch.sns.core.domain.graph.ScopeFields.choiceKinds -> {
                    val f = b.wire.firstOrNull { it["key"] == c.key }
                    val def = com.arch.sns.core.domain.graph.ScopeFields.defFor(b, c.key) { id -> ops?.blockOf?.invoke(id) }
                    ChoiceValueChips(def, f?.let { com.arch.sns.core.domain.graph.ScopeFields.picked(it) }.orEmpty(), small = true)
                }
                // 리스트(2026-11-30): 항목 알약(두 개까지 + `+N`).
                c.kind == "items" -> ListValuePills(listItemsOf(b.wire.firstOrNull { it["key"] == c.key }), small = true)
                else -> Text(cell.text, color = Paper.ink, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Start)
            }
        }
    }
}

