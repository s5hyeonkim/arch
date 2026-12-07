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
 * 표로 보기(2026-11-17, 명세 "표로 보기"). 하위 줄 + 가운데 원자(이 기록) 항목.
 * 폭·높이 넘치면 가로·세로 스크롤. 칸·표 본체는 PathTableCells / PathTableSheets.
 */

@Composable
internal fun PathTable(
    groups: List<RecordPath.Group>,
    key: String,
    addLabel: String,
    onItem: (RecordPath.Group) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
    /** 가운데 원자. 있으면 `전체`의 맨 앞 표로 항목을 보여 준다. */
    self: RecordPath.Group? = null,
    /** 맨 아래 줄에서 타이틀(과 항목)을 적어 추가(그 분류 하위). */
    /** 새 줄로 기록 만들기. 만든 기록 id(못 만들면 null). */
    onAddRow: (keyword: String, title: String, fields: List<Map<String, Any?>>) -> String? = { _, _, _ -> onAdd(); null },
    /** 맨 오른쪽 열에서 항목 이름을 적어 그 기록 편집으로(필드 추가). */
    onAddColumn: (editId: String, keyName: String) -> Unit = { _, _ -> },
    /** 링크 칸을 누르면 이어진 기록으로(2026-11-17). */
    onLink: (String) -> Unit = {},
    /** 고칠 수 있는 기록인가(내 기록·편집 공유). */
    canEdit: (com.arch.sns.core.domain.graph.GraphBlock) -> Boolean = { false },
    /** 칸을 고쳐 저장: (기록 id, 바뀐 칸 목록). */
    onSaveCell: (String, List<Map<String, Any?>>) -> Unit = { _, _ -> },
    /** 새 줄을 칸마다 보낼 때 이미 만든 기록 고치기: (기록 id, 타이틀, 칸 목록). */
    onSaveDraft: (String, String, List<Map<String, Any?>>) -> Unit = { _, _, _ -> },
    /** 이 기록을 링크한 기록: (링크 칸 이름, 기록). 표에 `← 이름` 열로(2026-11-17). */
    backlinks: (RecordPath.Group) -> List<Pair<String, com.arch.sns.core.domain.graph.GraphBlock>> = { emptyList() },
    /** 타이틀 바꾸기: (기록 id, 새 타이틀, 같은 기록 모두). */
    onRename: (String, String, Boolean) -> Unit = { _, _, _ -> },
    /** 분류 칩을 몇 개까지 펼칠지(Cover 3, 그 밖 5). PathSizing.tableChipLimit(2026-11-17). */
    chipLimit: Int = 5,
    /** 표 한 장 전체보기(머리 오른쪽 버튼, 2026-11-18). */
    tableFull: Boolean = false,
    onTableFull: (Boolean) -> Unit = {},
    /** 두 손가락으로 모았는데 펼친 표가 아니면: 이전 화면으로(2026-11-18). */
    onPinchBack: () -> Unit = {},
    /** 기록 지우기(지우기 창). */
    onDeleteRow: (String) -> Unit = {},
    /** 링크 고치기 창의 기록 찾기(빈 말이면 최근 기록). */
    linkSearch: (String) -> List<com.arch.sns.core.domain.graph.GraphBlock> = { emptyList() },
    blockOf: (String) -> com.arch.sns.core.domain.graph.GraphBlock? = { null },
) {
    // 타이틀·항목 이름 바꾸기와 지우기(2026-11-17): 타이틀·열 머리를 꾹 눌러 메뉴.
    val ops = remember { TableOps() }
    ops.canEdit = canEdit
    ops.blockOf = blockOf
    ops.saveCell = onSaveCell
    ops.renameTitle = onRename
    ops.deleteRow = onDeleteRow
    ops.search = linkSearch
    // 맨 아래 합계/평균 고르기(2026-11-17). 기본 Auto(점수·백분율 평균, 그 밖 합계).
    val context = androidx.compose.ui.platform.LocalContext.current
    var aggs by remember { mutableStateOf(loadAggs(context)) }
    // 숨긴 열(2026-11-19): 열 머리 꾹 → 숨기기, 제목줄 `숨긴 열 N`에서 다시 보이기.
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (ops.hidden.isEmpty()) ops.hidden = loadHidden(context)
        if (ops.order.isEmpty()) ops.order = loadOrder(context)
    }
    ops.setHidden = { k, cols -> ops.hidden = ops.hidden + (k to cols); saveHidden(context, k, cols) }
    // 열 순서(2026-11-19): 열 머리 꾹 → ‹ ›로 옮김. 순서를 먼저, 그다음 숨기기.
    ops.setOrder = { k, keys -> ops.order = ops.order + (k to keys); saveOrder(context, k, keys) }
    val hidden = ops.hidden
    val order = ops.order
    // 선택 열 거르기(2026-11-19): 열 머리를 눌러 옵션을 고르면 그 분류 표는 고른 옵션의 줄만(합계도 그 줄로).
    val filters = ops.filters
    val raw = remember(groups, self?.instances?.map { it.id }, aggs) { RecordTable.sheets(groups, self, aggs = aggs, backlinks = backlinks) }
    ops.choiceCounts = remember(raw) { raw.associate { hideKey(it) to RecordTable.choiceCounts(it) } }
    // 정렬(2026-11-19): 열 머리·타이틀 머리를 눌러 가나다·숫자·날짜 순. 거른 뒤에 세운다.
    val sorts = ops.sorts
    val all = remember(raw, groups, aggs, hidden, order, filters, sorts) {
        val base = if (filters.isEmpty()) raw
        else RecordTable.sheets(groups.filter { g -> RecordTable.passes(g.latest, filters["kw:" + g.latest.keyword]) }, self, aggs = aggs, backlinks = backlinks)
        base.map { s -> RecordTable.sortRows(RecordTable.hideColumns(RecordTable.orderColumns(s, order[hideKey(s)].orEmpty()), hidden[hideKey(s)].orEmpty()), sorts[hideKey(s)]) }
    }
    // 맨 아래 줄의 칸을 누르면 그 항목만 합계 ↔ 평균.
    val toggle: (String, String, String) -> Unit = { keyword, column, now ->
        val next = if (now == "합계") RecordTable.Agg.Average else RecordTable.Agg.Sum
        val k = RecordTable.aggKey(keyword, column)
        aggs = aggs + (k to next)
        saveAgg(context, k, next)
    }
    // 칩: 전체 + 하위 분류들. 가운데 원자 표는 전체에서만 보인다(2026-11-17).
    val kids = all.filter { !it.self }
    var picked by remember(key) { mutableStateOf<String?>(null) }
    val sheet = kids.firstOrNull { it.keyword == picked }
    // 이 기록 표를 전체보기로 연 때(2026-11-18). 분류 이름과 겹치지 않는 표시.
    val selfSheet = all.firstOrNull { it.self }
    val selfOpen = picked == SELF_PICK && selfSheet != null
    if (all.isEmpty()) {
        // 비어 있으면 추가 줄만
        Box(modifier.fillMaxWidth().tableGlass().clickable(onClick = onAdd).padding(14.dp)) {
            Text("+ $addLabel 추가", color = Paper.accentInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        return
    }
    TableDialogs(ops)
    // URL 칸 아이콘: 열기 전에 묻는다(2026-11-19, 상세·기록 화면과 같게).
    UrlOpenDialog(ops.askUrl) { ops.askUrl = null }
    androidx.compose.runtime.CompositionLocalProvider(LocalOps provides ops) {
    // 두 손가락(2026-11-18): 벌리면 표 펼치기(전체 보기면 첫 분류 표를), 모으면 접기, 접힌 표에서 모으면 이전 화면으로.
    val pinchHaptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    Column(
        modifier.pinchToggle(
            onOut = {
                if (!tableFull) {
                    if (sheet == null) kids.firstOrNull()?.let { picked = it.keyword }
                    pinchHaptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.GestureThresholdActivate)
                    onTableFull(true)
                }
            },
            onIn = {
                pinchHaptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.GestureThresholdActivate)
                if (tableFull) onTableFull(false) else onPinchBack()
            },
        ),
    ) {
        // 펼치기·접기는 표 제목줄 오른쪽 같은 자리(2026-11-18).
        // 표 전체보기 중에는 분류 칩 숨김(2026-11-18).
        if (!tableFull) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // 반짝임(2026-11-17): 고른 칩은 빛줄기가 천천히 지나가고, 나머지는 분류 색이 숨 쉬듯. 애니메이션 줄이기면 멈춘다.
                    val glitter = twinkle()
                    // (고를 값, 글자, 개수, 색). 전체는 null.
                    val chips = listOf(Triple<String?, String, Int>(null, "전체", all.sumOf { it.rows.size })) +
                        kids.map { Triple<String?, String, Int>(it.keyword, "@${it.keyword}", it.rows.size) }
                    // 분류 칩 한도([chipLimit])까지는 칩, 넘으면 드롭박스(2026-11-17).
                    if (kids.size <= chipLimit) {
                        chips.forEachIndexed { i, (k, label, count) ->
                            TableChip(i, k, label, count, on = k == sheet?.keyword, glitter = glitter) { picked = k }
                        }
                    } else {
                        var open by remember { mutableStateOf(false) }
                        val cur = chips.first { it.first == sheet?.keyword }
                        Box {
                            TableChip(0, cur.first, cur.second, cur.third, on = true, glitter = glitter, mark = if (open) "▴" else "▾") { open = !open }
                            if (open) {
                                androidx.compose.ui.window.Popup(
                                    alignment = Alignment.TopStart,
                                    offset = androidx.compose.ui.unit.IntOffset(0, with(androidx.compose.ui.platform.LocalDensity.current) { 36.dp.roundToPx() }),
                                    onDismissRequest = { open = false },
                                    properties = androidx.compose.ui.window.PopupProperties(focusable = true),
                                ) {
                                    Column(
                                        Modifier.width(196.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Paper.white)
                                            .border(1.dp, Paper.border, RoundedCornerShape(12.dp))
                                            .padding(vertical = 4.dp)
                                            .heightIn(max = 300.dp)
                                            .verticalScroll(rememberScrollState()),
                                    ) {
                                        chips.forEach { (k, label, count) ->
                                            val on = k == sheet?.keyword
                                            Row(
                                                Modifier.fillMaxWidth().padding(horizontal = 4.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(if (on) (if (k == null) Paper.chip else GraphColors.keyword(k).copy(alpha = 0.55f)) else Color.Transparent)
                                                    .clickable { open = false; picked = k }
                                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(label, color = Paper.ink, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                                Text("$count", color = Paper.sub, fontSize = 11.5.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (sheet == null && !tableFull) {
            // 전체: 분류마다 제 크기의 표를 나란히, 폭이 모자라면 다음 줄로. 추가 칸 없음.
            Box(Modifier.fillMaxWidth().weight(1f, fill = true).verticalScroll(rememberScrollState())) {
                Flow(10.dp, Modifier.fillMaxWidth()) {
                    all.forEach { s ->
                        MiniTable(
                            s, onItem, toggle, onLink, canEdit, onSaveCell,
                            onExpand = {
                                picked = if (s.self) SELF_PICK else s.keyword
                                onTableFull(true)
                            },
                        )
                    }
                }
            }
        } else if (selfOpen && tableFull) {
            // 이 기록 표 전체보기: 회차 하나면 세로, 여럿이면 가로(2026-11-19).
            Box(Modifier.fillMaxWidth().weight(1f, fill = true).verticalScroll(rememberScrollState())) {
                val self = selfSheet
                if (self.rows.size <= 1) {
                    SelfTable(self, onLink, canEdit, onSaveCell, onExpand = { onTableFull(false) }, full = true)
                } else {
                    MiniTable(
                        self, onItem, toggle, onLink, canEdit, onSaveCell,
                        onExpand = { onTableFull(false) },
                    )
                }
            }
        } else {
            val shown = sheet ?: kids.firstOrNull() ?: all.first()
            // 선택 칸 필터 칩(12-07): 표 바로 위, 단일·다중 선택 칸마다 한 줄.
            if (!shown.self) TableFilterBar(shown, ops)
            OneTable(
                shown, onItem, onAddRow, onAddColumn, toggle, onLink, canEdit, onSaveCell, onSaveDraft,
                Modifier.fillMaxWidth().weight(1f, fill = true),
                tableFull = tableFull,
                onToggleFull = { onTableFull(!tableFull) },
            )
        }
    }
    }
}


@Composable
internal fun TableDialogs(ops: TableOps) {
    LinkDialog(ops)
    ops.askAll?.let { (g, title) ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { ops.askAll = null },
            text = { Text("다른 시간대의 같은 기록들도 한번에 바꿀까요?", color = Paper.ink, fontSize = 15.sp) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { ops.askAll = null; ops.renameTitle(g.latest.id, title, true) }) { Text("예", color = Paper.accentInk, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { ops.askAll = null; ops.renameTitle(g.latest.id, title, false) }) { Text("아니오", color = Paper.sub) }
            },
            containerColor = Paper.white,
        )
    }
    ops.dropCol?.let { (sheet, c) ->
        val n = ops.owners(sheet, c).size
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { ops.dropCol = null },
            title = { Text("‘${c.key}’ 항목을 지울까요?", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
            text = { Text("내 기록 ${n}개에서 이 항목과 값이 지워져요.", color = Paper.sub, fontSize = 13.sp) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { ops.dropCol = null; ops.dropColumn(sheet, c) }) { Text("지우기", color = Paper.error, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { ops.dropCol = null }) { Text("취소", color = Paper.sub) }
            },
            containerColor = Paper.white,
        )
    }
    ops.askRetype?.let { a ->
        val label = kindName(a.kind)
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { ops.askRetype = null },
            title = { Text("‘${a.column.key}’ 자료형을 바꿀까요?", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "내 기록 ${a.count}개에 「$label」로 한꺼번에 적용돼요. 바꿀 수 있는 값은 옮기고, 안 맞는 값만 비워요.",
                    color = Paper.sub,
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { ops.confirmRetype() }) {
                    Text("바꾸기", color = Paper.accentInk, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { ops.askRetype = null }) { Text("취소", color = Paper.sub) }
            },
            containerColor = Paper.white,
        )
    }
}

/** 전체 보기에서 이 기록 표를 연 표시(분류 이름이 될 수 없는 값). */
private const val SELF_PICK = "\u0000self"
