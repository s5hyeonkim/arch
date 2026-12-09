package com.arch.sns.feature.graph

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.zIndex
import com.arch.sns.core.domain.graph.ReorderDrop
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphWire

/**
 * 기록 양식 카드(2026-11-10). 새 기록 화면과 기록 편집이 함께 쓴다.
 * 안내 · 종류(편집이면 고정) · (새 종류면) 색 · 타이틀 · 상위 · 항목 · 기록 링크.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecordFormCard(
    state: RecordFormState,
    vm: RecordForm,
    /** 장소 아래 `기간` 줄(2026-11-30). */
    period: (@Composable () -> Unit)? = null,
) {
    val d = state.draft
    var guide by remember { mutableStateOf(false) }
    run {
        Box(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Paper.white)
                .border(1.dp, Paper.border, RoundedCornerShape(14.dp)).padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 16.dp),
        ) {
            // 카드 오른쪽 위 "안내" 하나(2026-11-10). 누르면 표로 된 안내 창(2026-11-11, 줄마다 말풍선은 없앰).
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Row(
                    Modifier.clip(RoundedCornerShape(999.dp)).clickable { guide = true }.padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(GraphIcons.Info, contentDescription = null, tint = Paper.faint, modifier = Modifier.size(16.dp))
                    Text(" 안내", color = Paper.faint, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
            // 사진(2026-11-10): 종류 위에 네모 칸 한 줄. 3장까지, 첫 장이 대표.
            PhotoRow(d.photos, vm, if (d.errorKey == PHOTOS_SLOT) d.error else null)
            // 분류(키워드): 이 정보의 성격. 왼쪽 이름표, @입력, 오른쪽 "필수"
            LabeledLine("분류", trailing = if (state.keywordLocked) null else "필수", bad = d.errorKey == "@") {
                Text("@", color = if (d.keyword.isBlank()) Paper.sub else Paper.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                // 이미 있는 기록을 고칠 때는 종류를 바꾸지 않는다(글자만).
                if (state.keywordLocked && state.keywordEditable) Box(Modifier.weight(1f)) {
                    Input(d.keyword, "예: 맛집", vm::setKeyword, TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Paper.ink), hintSize = 14.sp)
                }
                else if (state.keywordLocked) Text(d.keyword, color = Paper.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(horizontal = 4.dp, vertical = 8.dp))
                else Box(Modifier.weight(1f)) {
                    Input(d.keyword, "예: 맛집", vm::setKeyword, TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Paper.ink), onFocus = { vm.setKeywordOpen(true) }, hintSize = 14.sp)
                }
                if (d.keyword.isNotBlank()) {
                    // 새 종류면 점을 눌러 색 줄을 다시 연다.
                    Box(
                        // 새 종류이거나 기록 편집이면 점을 눌러 색 줄을 연다(편집은 이 종류의 모든 기록 색, 2026-11-10).
                        Modifier.size(32.dp).clip(CircleShape).clickable(enabled = state.isNewKeyword || state.keywordLocked) { vm.openColor() },
                        contentAlignment = Alignment.Center,
                    ) {
                        val big = state.isNewKeyword || state.keywordLocked
                        Box(
                            Modifier.size(if (big) 14.dp else 10.dp).clip(CircleShape).background(GraphColors.swatch(state.keywordColorIndex))
                                .border(1.dp, Paper.border, CircleShape),
                        )
                    }
                }
            }
            if (state.keywordOpen) KeywordList(state, vm)
            // 새 종류면 색 고르기(2026-11-10). 처음엔 가장 덜 쓴 색이 골라져 있다. 있는 종류는 그 색 그대로.
            if (state.showColor) {
                LabeledLine("색", trailing = if (state.keywordLocked) "모든 기록" else "새 분류") {
                    KeywordSwatches(state.keywordColorIndex, vm::setNewColor, Modifier.padding(vertical = 8.dp))
                }
            }
            if (d.errorKey == "@") Err(d.error)
            // 타이틀: 이 정보가 무엇에 대한 것인가
            LabeledLine("타이틀", trailing = "필수", bad = d.errorKey == "title") {
                Box(Modifier.weight(1f)) {
                    // 상위가 있으면 비워 둬도 상위 타이틀로(12-08). 예시 자리에 그 이름.
                    val auto = remember(d.rows, state.graph, state.keywordLocked) { if (state.keywordLocked) null else d.parentTitleFor(state.graph) }
                    Input(d.title, auto ?: "예: 광장시장 빈대떡", vm::setTitle, TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Paper.ink), onFocus = { vm.setKeywordOpen(false); vm.setTitleOpen(true) }, hintSize = 14.sp)
                }
            }
            if (state.titleOpen && !state.keywordLocked) TitleList(state, vm)
            // 기록 색(12-09): 같은 분류라도 기록마다. 자동(분류·타이틀로 정함) 또는 직접 고르기. 바로 저장, 모든 회차에 같게.
            val colorTitle = d.title.trim()
            if (d.keyword.isNotBlank() && colorTitle.isNotEmpty()) RecordColorLine(d.keyword.trim(), colorTitle, vm)
            if (d.errorKey == "title") Err(d.error)
            // 상위: 어디에 속하나. 늘 한 줄, 비워도 된다.
            d.rows.forEachIndexed { i, r -> if (r.kind == "parent") ParentLine(i, r, state, vm) }
            // 장소: 상위 아래 따로 한 줄(2026-11-11). 고르면 주소 항목이 채워진다.
            d.rows.forEachIndexed { i, r -> if (r.isPlaceSlot) PlaceLine(i, r, state, vm) }
            // 기간: 장소 아래(2026-11-30, 예전 맨 위 `언제` 줄).
            period?.invoke()
            // 선택 칸(2026-11-18): 상위에서 물려받은 칸과 이 기록의 칸을 옵션 칩으로 고른다.
            ChoiceLines(state, vm)

            // 항목: 이 블록에 적는 내용
            SectionHead("항목")
            FieldRows(d, state.graph, vm)
            AddButton("+ 항목 추가", vm::addRow)

            // 블록 링크: 이 블록이 가리키는 블록(선택)
            SectionHead("기록 링크")
            if (d.rows.any { it.kind == "block" }) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Paper.bg).padding(horizontal = 10.dp, vertical = 4.dp)) {
                    d.rows.forEachIndexed { i, r -> if (r.kind == "block") LinkRow(i, r, state, vm) }
                }
            }
            AddButton("+ 기록 링크 추가", vm::addLink)
        }
        if (guide) RecordGuideDialog { guide = false }
        state.askRetypeKind?.let { a ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = vm::dismissRetypeKind,
                title = {
                    Text(
                        "‘${a.key}’ 자료형을 바꿀까요?",
                        color = Paper.ink,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                text = {
                    Text(
                        "같은 기록 ${a.count}개에 「${kindName(a.toKind)}」로 한꺼번에 적용돼요. 바꿀 수 있는 값은 옮기고, 안 맞는 값만 비워요.",
                        color = Paper.sub,
                        fontSize = 13.sp,
                    )
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = vm::confirmRetypeKind) {
                        Text("바꾸기", color = Paper.accentInk, fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = vm::dismissRetypeKind) {
                        Text("취소", color = Paper.sub)
                    }
                },
                containerColor = Paper.white,
            )
        }
        }
    }
}

/**
 * 항목 줄들(2026-11-30). 항목이 둘 이상이면 왼쪽 손잡이를 끌어 순서를 바꾼다.
 * 줄 높이가 제각각이라(리스트·안내 칩) 재어 둔 위아래로 가장 가까운 자리를 고른다. 이웃은 끈 줄 높이만큼 비켜 준다.
 */
@Composable
private fun FieldRows(d: EditDraft, graph: ConnectionGraph, vm: RecordForm) {
    val fieldIdx = d.rows.indices.filter { j ->
        val r = d.rows[j]
        !r.isLink && !r.isPlaceSlot && r.kind !in com.arch.sns.core.domain.graph.ScopeFields.choiceKinds
    }
    val idxNow by rememberUpdatedState(fieldIdx)
    var dragRow by remember { mutableStateOf<Int?>(null) }
    var dragY by remember { mutableFloatStateOf(0f) }
    val spans = remember { mutableStateMapOf<Int, Pair<Float, Float>>() }
    fun target(): Int {
        val row = dragRow ?: return -1
        val (t, b) = spans[row] ?: return -1
        val idx = idxNow
        val c = (t + b) / 2f + dragY
        return ReorderDrop.nearestIndex(
            c,
            FloatArray(idx.size) { spans[idx[it]]?.first ?: 0f },
            FloatArray(idx.size) { spans[idx[it]]?.second ?: 0f },
        )
    }
    val from = dragRow?.let { fieldIdx.indexOf(it) } ?: -1
    val to = if (from >= 0) target() else -1
    val dragH = dragRow?.let { spans[it] }?.let { it.second - it.first } ?: 0f
    Column(Modifier.fillMaxWidth()) {
        fieldIdx.forEachIndexed { pos, i ->
            val r = d.rows[i]
            val moving = dragRow == i
            val gap = if (from >= 0 && to >= 0) ReorderDrop.gapSlots(from, to, pos) else 0
            val shift by animateFloatAsState(if (moving) 0f else gap * dragH, tween(220), label = "fieldGap")
            Box(
                Modifier.fillMaxWidth()
                    .onGloballyPositioned { c ->
                        val y = c.positionInParent().y
                        spans[i] = y to (y + c.size.height)
                    }
                    .zIndex(if (moving) 1f else 0f)
                    .graphicsLayer {
                        translationY = if (moving) dragY else shift
                        shadowElevation = if (moving) 6f else 0f
                    }
                    .then(if (moving) Modifier.background(Paper.white) else Modifier),
            ) {
                FieldRow(
                    i, r, d, graph, vm,
                    handle = if (fieldIdx.size < 2) null else Modifier.pointerInput(i, fieldIdx.size) {
                        detectDragGestures(
                            onDragStart = { dragRow = i; dragY = 0f },
                            onDragEnd = {
                                val at = target()
                                val toRow = idxNow.getOrNull(at)
                                if (toRow != null && toRow != i) vm.moveRow(i, toRow)
                                dragRow = null; dragY = 0f
                            },
                            onDragCancel = { dragRow = null; dragY = 0f },
                        ) { change, amount -> change.consume(); dragY += amount.y }
                    },
                )
            }
        }
    }
}

/** 기록 색 줄(12-09): 지금 색 점과 `자동`/`직접`. 누르면 펼쳐 `자동` 칩과 10색. */
@Composable
private fun RecordColorLine(keyword: String, title: String, vm: RecordForm) {
    var open by remember { mutableStateOf(false) }
    val picked = GraphColors.recordPicked(keyword, title)
    val idx = GraphColors.recordIndex(keyword, title)
    LabeledLine("기록 색", trailing = if (picked == null) "자동" else "직접") {
        Column(Modifier.weight(1f)) {
            Row(
                Modifier.clip(RoundedCornerShape(10.dp)).clickable { open = !open }.padding(vertical = 8.dp)
                    .semantics { contentDescription = "기록 색 고르기, 지금 ${if (picked == null) "자동" else "직접"}" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(14.dp).clip(CircleShape).background(GraphColors.swatch(idx)).border(1.dp, Paper.border, CircleShape))
                Spacer(Modifier.width(8.dp))
                Text(if (open) "접기" else "바꾸기", color = Paper.sub, fontSize = 13.sp)
            }
            if (open) {
                Text(
                    "자동", color = if (picked == null) Paper.accentInk else Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 6.dp).clip(RoundedCornerShape(999.dp))
                        .background(if (picked == null) Paper.accent else Paper.chip)
                        .clickable { vm.setRecordColor(keyword, title, null) }.padding(horizontal = 12.dp, vertical = 6.dp),
                )
                KeywordSwatches(picked ?: -1, { vm.setRecordColor(keyword, title, it) }, Modifier.padding(bottom = 8.dp))
            }
        }
    }
}
