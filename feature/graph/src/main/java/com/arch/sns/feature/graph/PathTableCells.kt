package com.arch.sns.feature.graph

import androidx.compose.ui.graphics.graphicsLayer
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
    val active = if (choiceCol) ops!!.filterOf(sheet)?.takeIf { it.key == c.key } else null
    val sorted = if (menuCol) ops!!.sortOf(sheet)?.takeIf { it.key == c.key } else null
    val tap: () -> Unit = if (menuCol) ({ filterMenu = true }) else ({})
    Box(
        Modifier.width(width).height(height).background(bg).border(0.5.dp, LocalGrid.current)
            .then(
                when {
                    can -> Modifier.combinedClickable(onClick = tap, onLongClick = withBuzz { ops!!.renameCol = here })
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
        // 머리 패널(2026-11-19 다시): 위 정렬 토글, 선택 열이면 아래 거르기 칩. 모두 바로 반영, 패널은 열린 채.
        if (menuCol) {
            HeadPanel(expanded = filterMenu, onDismiss = { filterMenu = false }) {
                SortToggle(sheet, c.key, if (choiceCol) RecordTable.SortKind.Text else RecordTable.sortKind(c.kind), ops!!)
                if (choiceCol) {
                    val counts = ops.choiceCounts[hideKey(sheet)]?.get(c.key).orEmpty()
                    val owner = sheet.rows.firstOrNull { r -> r.group.latest.wire.any { it["key"] == c.key } }?.group?.latest
                    val def = owner?.let { com.arch.sns.core.domain.graph.ScopeFields.defFor(it, c.key) { id -> ops.blockOf(id) } }
                    FilterChips(c.key, counts, def, active?.values.orEmpty()) { next -> ops.setFilter(sheet, if (next.isEmpty()) null else RecordTable.ChoiceFilter(c.key, next)) }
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
                .combinedClickable(onClick = { onItem(go) }, onLongClick = if (can) ({ ops!!.rowMenu = key }) else null)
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
            c.kind == "url" && editable && cell == null -> ({ edit!!.setEditing(here) })
            !editable -> null
            c.kind == "check" -> ({
                val on = RecordTable.toggledCheck(r, c)
                haptic.performHapticFeedback(if (GraphWire.checkOf(on["value"])) androidx.compose.ui.hapticfeedback.HapticFeedbackType.ToggleOn else androidx.compose.ui.hapticfeedback.HapticFeedbackType.ToggleOff)
                edit!!.save(b.id, RecordTable.withCell(b, c, on))
            })
            else -> ({ edit!!.setEditing(here) })
        }
        val longTap: (() -> Unit)? = when {
            cell != null && linkOpen != null -> linkOpen
            c.kind == "url" && editable -> ({ edit!!.setEditing(here) })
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
 * 정렬 토글(2026-11-19): 한 줄 `정렬` + 알약 하나. 누를 때마다 정순 ↔ 역순(처음 누르면 정순).
 * 정렬 중이면 오른쪽에 `해제`. 숫자는 작은 수/큰 수, 날짜는 오래된/최근, 그 밖은 가나다/역순.
 */
@Composable
internal fun SortToggle(sheet: RecordTable.Sheet, key: String, kind: RecordTable.SortKind, ops: TableOps) {
    val cur = ops.sortOf(sheet)?.takeIf { it.key == key }
    val (up, down) = when (kind) {
        RecordTable.SortKind.Number -> "작은 수부터" to "큰 수부터"
        RecordTable.SortKind.Date -> "오래된 날부터" to "최근 날부터"
        RecordTable.SortKind.Text -> "가나다순" to "역순"
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("정렬", color = Paper.sub, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(44.dp))
        val on = cur != null
        Row(
            Modifier.height(32.dp).clip(RoundedCornerShape(999.dp))
                .background(if (on) Paper.accentInk else Paper.chip)
                .clickable { ops.setSort(sheet, RecordTable.Sort(key, desc = cur?.desc == false)) }
                .padding(horizontal = 12.dp)
                .semantics { contentDescription = if (cur == null) "정렬하기" else if (cur.desc) "$down, 눌러 $up" else "$up, 눌러 $down" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                when { cur == null -> "↑↓"; cur.desc -> "↓"; else -> "↑" },
                color = if (on) Paper.onInk else Paper.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                when { cur == null -> up; cur.desc -> down; else -> up },
                color = if (on) Paper.onInk else Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.weight(1f))
        if (on) Text(
            "해제", color = Paper.sub, fontSize = 12.sp,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { ops.setSort(sheet, null) }.padding(horizontal = 8.dp, vertical = 6.dp),
        )
    }
}

/** 거르기 칩(2026-11-19): 옵션마다 칩(고르면 옵션 색 바탕·굵게, 아니면 테두리와 색 점) + 줄 수. 거르는 중이면 `모두 보기`. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FilterChips(key: String, counts: List<Pair<String, Int>>, def: Map<String, Any?>?, chosen: Set<String>, onChange: (Set<String>) -> Unit) {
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
