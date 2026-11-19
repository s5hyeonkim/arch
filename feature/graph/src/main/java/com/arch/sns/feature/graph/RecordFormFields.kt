package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import kotlinx.coroutines.launch

/** 이름표 칸 너비(이름 + pill + ⓘ). */
internal val LABEL_W = 88.dp

@Composable
internal fun LabeledLine(label: String, trailing: String? = null, bad: Boolean = false, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.width(LABEL_W), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = if (bad) Paper.error else Paper.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            if (trailing != null) { Spacer(Modifier.width(4.dp)); NeedPill(trailing) }
        }
        content()
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(if (bad) Paper.error else Paper.line))
}

@Composable
internal fun NeedPill(text: String) {
    val need = text == "필수"
    Text(
        text,
        // 비중을 낮춘 작은 pill(2026-11-10)
        color = if (need) Paper.error else Paper.faint,
        fontSize = 9.sp,
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(if (need) Paper.dangerSoft else Paper.chip).padding(horizontal = 5.dp, vertical = 1.dp),
    )
}


@Composable
internal fun SectionHead(title: String) {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier, verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(6.dp))
            NeedPill("선택")
        }
    }
}

@Composable
internal fun AddButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).border(1.dp, Paper.boxLine, RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KeywordList(state: RecordFormState, vm: RecordForm) {
    val d = state.draft
    val found = vm.keywords(state.graph, d.keyword)
    Column(
        Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(10.dp)).background(Paper.bg)
            .border(1.dp, Paper.border, RoundedCornerShape(10.dp)),
    ) {
        found.forEach { (k, n) ->
            Row(Modifier.fillMaxWidth().clickable { vm.pickKeyword(k) }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(GraphColors.keyword(k)))
                Text("  @$k", color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Text("기록 $n", color = Paper.sub, fontSize = 12.sp)
            }
        }
        val typed = d.keyword.trim()
        if (typed.isNotEmpty() && found.none { it.first == typed }) {
            Row(Modifier.fillMaxWidth().clickable { vm.pickKeyword(typed) }.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text("+ 새 분류 @$typed", color = Paper.accentInk, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
        // 자주 쓰는 종류(2026-11-11): 아직 적지 않았으면 처음 쓰는 사람도 고를 수 있게 칩으로.
        val presets = KEYWORD_PRESETS.filter { p -> found.none { it.first == p } }
        if (typed.isEmpty() && presets.isNotEmpty()) {
            Text("자주 쓰는 분류", color = Paper.sub, fontSize = 12.sp, modifier = Modifier.padding(start = 12.dp, top = 10.dp))
            androidx.compose.foundation.layout.FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                presets.forEach { p ->
                    Row(
                        Modifier.clip(RoundedCornerShape(999.dp)).background(Paper.chip).clickable { vm.pickKeyword(p) }.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(GraphColors.keyword(p)))
                        Text(" $p", color = Paper.ink, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

/**
 * 타이틀 추천(2026-11-15): 고른 분류에 이미 있는 타이틀(친 글자가 들어 있는 것, 최근 순 6개).
 * 한 줄: 분류 색 점 · 타이틀 · 기록 N · 최근 날짜. 고르면 같은 기록으로 추가된다. 마지막 줄 `+ 새 타이틀 'ㅁㅁ' 추가`.
 * 그 분류에 타이틀이 하나도 없으면(새 분류) 펼치지 않는다.
 */
@Composable
internal fun TitleList(state: RecordFormState, vm: RecordForm) {
    val d = state.draft
    val all = remember(state.graph, d.keyword) { state.graph.keywordTitles(d.keyword).firstOrNull()?.second.orEmpty() }
    if (all.isEmpty()) return
    val typed = d.title.trim()
    val w = ConnectionGraph.normalize(typed)
    // 지금 고른 상위 아래 기록을 먼저(2026-11-15). 같은 타이틀이라도 상위가 다르면 따로 한 줄.
    val parent = d.rows.firstOrNull { it.kind == "parent" }?.targets?.firstOrNull()
    val found = all.filter { w.isEmpty() || ConnectionGraph.normalize(it.title).contains(w) }
        .sortedBy { if (parent != null && it.parentId == parent) 0 else 1 }.take(6)
    val exact = all.any { ConnectionGraph.normalize(it.title) == w && it.parentId == parent }
    if (found.isEmpty() && typed.isEmpty()) return
    Column(
        Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(10.dp)).background(Paper.bg)
            .border(1.dp, Paper.border, RoundedCornerShape(10.dp)),
    ) {
        found.forEach { t ->
            Row(Modifier.fillMaxWidth().clickable { vm.pickTitle(t.title, t.parentId) }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(GraphColors.keyword(d.keyword.trim())))
                Text("  ${t.title}", color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                // 상위가 있으면 흐리게 `· 상위 타이틀`(같은 이름이 여러 상위에 있을 때 가르려고).
                Text(t.parentTitle?.let { " · $it" }.orEmpty(), color = Paper.sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("기록 ${t.count} · ${fullDate(t.latestAt).drop(2)}", color = Paper.sub, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
            }
        }
        if (typed.isNotEmpty() && !exact) {
            Row(Modifier.fillMaxWidth().clickable { vm.setTitleOpen(false) }.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text("+ 새 타이틀 '$typed' 추가", color = Paper.accentInk, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** 처음 쓰는 사람에게 보여 줄 종류(2026-11-11). */
internal val KEYWORD_PRESETS = listOf("맛집", "카페", "여행", "독서", "영화", "운동")

/** 항목 한 줄: 키 · 자료형 · ×, 그 아래 값. */
@Composable
internal fun FieldRow(i: Int, r: EditRow, d: EditDraft, graph: ConnectionGraph, vm: RecordForm) {
    val valueFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val bad = d.errorKey != null && d.errorKey == r.key.trim()
    // 한 줄: 이름 칸 · 자료형 칩 · 값 칸 · ×(2026-11-10). 옆 표제 없이 흐린 예시만, 적고 나면 칸이 사라져 글자만 보인다.
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(84.dp)) {
                Input(
                    r.key, "예: 저자",
                    { typed ->
                        // `키: 값`을 치면 나누고 값 칸으로(2026-11-10).
                        val (row, split) = typedKey(r, typed, graph, d.keyword, otherKeys(d, i))
                        vm.setRow(i, row)
                        if (split && !isExtraKind(row.kind)) runCatching { valueFocus.requestFocus() }
                    },
                    TextStyle(fontSize = 13.sp, color = Paper.ink, fontWeight = FontWeight.Bold), bad = bad, boxed = true, soft = true,
                    onFocus = { vm.focus(i, PART_KEY); vm.setKeywordOpen(false) },
                )
            }
            Spacer(Modifier.width(6.dp))
            KindChip(r.kind) { vm.setKind(i, it) }
            Spacer(Modifier.width(6.dp))
            Box(Modifier.weight(1f)) {
                // 점수·장소(2026-11-10)는 전용 칸, 나머지는 글자 칸.
                if (isExtraKind(r.kind)) {
                    ExtraValueEditor(r, { vm.setRow(i, it) }, { vm.focus(i, PART_VALUE); vm.setKeywordOpen(false) }, recentPlaces(graph, r))
                } else {
                    Input(r.text, r.hint.ifEmpty { valueHint(r.kind) }, { vm.setText(i, it) }, TextStyle(fontSize = 14.sp, color = Paper.ink), boxed = true, soft = true, onFocus = { vm.focus(i, PART_VALUE); vm.setKeywordOpen(false) }, hintSize = 12.sp, dateTyping = r.kind == "date", focusRequester = valueFocus)
                }
            }
            if (r.kind == "money") CodeChip(r.code) { vm.setCode(i, it) }
            if (r.kind == "date") DateButton(r.text) { vm.setText(i, it) }
            Text("×", color = Paper.faint, fontSize = 18.sp, modifier = Modifier.clickable { vm.removeRow(i) }.padding(horizontal = 6.dp))
        }
        KeyHints(i, r, d, graph, d.keyword) { vm.setRow(i, it) }
        ValueHints(i, r, d, graph) { vm.setRow(i, it) }
        if (bad) Err(d.error)
    }
}


/** 상위 줄: 이름표 "상위", 속할 블록 찾기(하나), "선택". 관계 이름은 따로 받지 않는다. */
@Composable
internal fun ParentLine(i: Int, r: EditRow, state: RecordFormState, vm: RecordForm) {
    val d = state.draft
    val bad = d.errorKey != null && (d.errorKey == PARENT_SLOT || (r.key.isNotBlank() && d.errorKey == r.key.trim()))
    // 같은 기록으로 추가하는 중이면 상위를 고정(2026-11-15): 칩만, × 없이. 타이틀을 고치면 풀린다.
    if (state.parentLocked) {
        LabeledLine("상위", trailing = state.parentNote) {
            Box(Modifier.weight(1f).padding(vertical = 6.dp)) {
                val t = r.targets.firstOrNull()?.let { state.graph.byId[it] }
                if (t == null) Text("없음", color = Paper.sub, fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp))
                else Row(Modifier.clip(RoundedCornerShape(999.dp)).background(Paper.accentSoft).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(GraphColors.keyword(t.keyword)))
                    Text(" ${t.keyword} ${t.title}", color = Paper.accentInk, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp))
                }
            }
        }
        Text("같은 기록이라 상위가 같아요", color = Paper.sub, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp, start = 4.dp))
        return
    }
    LabeledLine("상위", trailing = "선택", bad = bad) {
        Box(Modifier.weight(1f).padding(vertical = 6.dp)) { Picker(i, r, state, vm, bad, "예: 독서 · 헤르만 헤세 읽기") }
    }
    Suggestions(i, r, state, vm)
    // 관계 이름은 받지 않는다(2026-11-10): 상위 칸의 키는 고른 블록의 종류(양식에 있으면 그 이름)로 저장.
    if (bad) Err(d.error)
}

/** 장소 줄(2026-11-11): 이름표 "장소" · "선택" · 카카오 장소 찾기(최근 장소 먼저). */
@Composable
internal fun PlaceLine(i: Int, r: EditRow, state: RecordFormState, vm: RecordForm) {
    val d = state.draft
    val bad = d.errorKey != null && d.errorKey == r.key.trim()
    LabeledLine("장소", trailing = "선택", bad = bad) {
        Box(Modifier.weight(1f).padding(vertical = 6.dp)) {
            ExtraValueEditor(r, { vm.setPlace(i, it) }, { vm.focus(i, PART_VALUE); vm.setKeywordOpen(false) }, recentPlaces(state.graph, r))
        }
    }
    if (bad) Err(d.error)
}

/** 블록 찾기 상자: 고른 블록 칩 + 더 찾는 입력칸. 상위는 하나, 링크는 10개까지. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Picker(
    i: Int,
    r: EditRow,
    state: RecordFormState,
    vm: RecordForm,
    bad: Boolean,
    hint: String,
    focusRequester: androidx.compose.ui.focus.FocusRequester? = null,
    onFocusLost: () -> Unit = {},
) {
    FlowRow(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Paper.white).border(1.dp, if (bad) Paper.error else Paper.border, RoundedCornerShape(8.dp)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        r.targets.mapNotNull { state.graph.byId[it] }.forEach { t ->
            Row(Modifier.clip(RoundedCornerShape(999.dp)).background(Paper.accentSoft).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(GraphColors.keyword(t.keyword)))
                Text(" ${t.keyword} ${t.title}", color = Paper.accentInk, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 200.dp))
                Text("×", color = Paper.sub, modifier = Modifier.clickable { vm.unpick(i, t.id) }.padding(horizontal = 6.dp))
            }
        }
        if (if (r.kind == "parent") r.targets.isEmpty() else r.targets.size < 10) {
            // 기록을 고른 뒤에는 `+ 링크 추가` pill(2026-11-17, 예전 흐린 "+ 더 찾기"). 누르면 찾기 칸이 된다.
            var more by remember(i) { mutableStateOf(false) }
            val moreFocus = remember { androidx.compose.ui.focus.FocusRequester() }
            androidx.compose.runtime.LaunchedEffect(more) { if (more) runCatching { moreFocus.requestFocus() } }
            if (r.targets.isNotEmpty() && !more && r.text.isBlank()) {
                LinkAddPill("링크 추가") { more = true }
            } else {
                Box(Modifier.widthIn(min = if (r.targets.isEmpty()) 120.dp else 96.dp)) {
                    Input(
                        r.text, if (r.targets.isEmpty()) hint else "찾기", { vm.setText(i, it) }, TextStyle(fontSize = 13.sp, color = Paper.ink),
                        onFocus = { vm.focus(i); vm.setKeywordOpen(false) },
                        focusRequester = if (r.targets.isEmpty()) focusRequester else moreFocus,
                        onFocusLost = { more = false; onFocusLost() },
                    )
                }
            }
        }
    }
}

/** 찾는 글자에 맞는 내 블록 후보(5개), 고르지 않았으면 "확인 안 됨". */
@Composable
internal fun Suggestions(i: Int, r: EditRow, state: RecordFormState, vm: RecordForm) {
    // 상위 추천(2026-11-16): 분류에 따라 같은 분류 기록들이 상위로 둔 기록을 먼저.
    val hints = if (r.kind == "parent" && state.draft.active == i)
        com.arch.sns.core.domain.graph.RecordPath.parentHints(state.graph, state.draft.keyword, exclude = setOf(state.draft.blockId) + r.targets)
    else emptyList()
    if (r.kind == "parent" && state.draft.active == i && r.text.isBlank() && r.targets.isEmpty() && hints.isNotEmpty()) {
        Text("@${state.draft.keyword.trim()} 기록이 자주 두는 상위", color = Paper.sub, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
        hints.forEach { c ->
            Row(Modifier.fillMaxWidth().clickable { vm.pick(i, c.id) }.padding(vertical = 7.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(GraphColors.keyword(c.keyword)))
                Text(" ${c.keyword} ${state.graph.pickLabel(c)}", color = Paper.ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(no(c), color = Paper.sub, fontSize = 11.sp)
            }
        }
        return
    }
    if (state.draft.active == i && r.text.isNotBlank()) {
        val q = ConnectionGraph.normalize(r.text.removePrefix("@"))
        val rank = hints.withIndex().associate { (n, b) -> b.id to n }
        val found = state.graph.blocks.asSequence()
            // 같은 기록은 가장 최근 것 하나만(2026-11-16).
            .filter { it.id !in r.targets && it.id != state.draft.blockId && !state.graph.isFolded(it) }
            .filter { ConnectionGraph.normalize(it.keyword + it.title).contains(q) || ConnectionGraph.normalize(it.title).contains(q) }
            .sortedBy { rank[it.id] ?: Int.MAX_VALUE }
            .take(5)
            .toList()
        // 맞는 기록이 없으면 빨간 글씨(2026-11-10).
        if (found.isEmpty()) Text(NO_RECORD, color = Paper.error, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, start = 4.dp))
        found.forEach { c ->
                Row(Modifier.fillMaxWidth().clickable { vm.pick(i, c.id) }.padding(vertical = 7.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(GraphColors.keyword(c.keyword)))
                    // 같은 이름이 다른 상위에도 있으면 경로로 가른다(2026-11-16).
                    Text(" ${c.keyword} ${state.graph.pickLabel(c)}", color = Paper.ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text(no(c), color = Paper.sub, fontSize = 11.sp)
                }
            }
    } else if (r.targets.isEmpty() && r.text.isNotBlank()) {
        Text("확인 안 됨: 후보에서 고르지 않았어요", color = Paper.faint, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

/** 블록 링크 한 줄: 찾기 상자(10개까지), ×, 아래 작게 링크 이름. */
@Composable
internal fun LinkRow(i: Int, r: EditRow, state: RecordFormState, vm: RecordForm) {
    val d = state.draft
    val bad = d.errorKey != null && d.errorKey == r.key.trim()
    // 한 줄: 링크 이름 · 기록 고르기 · ×(2026-11-10). 비어 있으면 흐린 예시 대신 **pill 버튼**(2026-11-17):
    // `+ 링크 이름`, `+ 기록 고르기`. 누르면 그 자리가 입력 칸이 되고 키보드가 올라온다. 빈 채로 나가면 다시 pill.
    var keyOn by remember(i) { mutableStateOf(false) }
    var pickOn by remember(i) { mutableStateOf(false) }
    val keyFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val pickFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(keyOn) { if (keyOn) runCatching { keyFocus.requestFocus() } }
    androidx.compose.runtime.LaunchedEffect(pickOn) { if (pickOn) runCatching { pickFocus.requestFocus() } }
    val keyPill = r.key.isBlank() && !keyOn && !bad
    val pickPill = r.targets.isEmpty() && r.text.isBlank() && !pickOn && !bad
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(96.dp)) {
                if (keyPill) {
                    LinkAddPill("링크 이름") { keyOn = true }
                } else {
                    Input(
                        r.key, "예: 추천", { vm.setKey(i, it) }, TextStyle(fontSize = 13.sp, color = Paper.ink, fontWeight = FontWeight.Bold),
                        bad = bad, boxed = true, soft = true, onFocus = { vm.focus(i); vm.setKeywordOpen(false) },
                        focusRequester = keyFocus, onFocusLost = { keyOn = false },
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            Box(Modifier.weight(1f)) {
                if (pickPill) {
                    LinkAddPill("기록 고르기") { pickOn = true }
                } else {
                    Picker(i, r, state, vm, bad, "예: 수레바퀴 아래서", focusRequester = pickFocus, onFocusLost = { pickOn = false })
                }
            }
            Text("×", color = Paper.faint, fontSize = 18.sp, modifier = Modifier.clickable { vm.removeRow(i) }.padding(horizontal = 6.dp))
        }
        Suggestions(i, r, state, vm)
        if (bad) Err(d.error)
    }
}

internal fun valueHint(kind: String) = when (kind) {
    "items" -> "예: 사과, 배"
    "number" -> "예: 320"
    "percent" -> "예: 40"
    "url" -> "예: https://…"
    "money" -> "예: 18000"
    "date" -> "예: 2025/04/03~04/05"
    else -> "예: 헤르만 헤세"
}

@Composable
internal fun Err(text: String?) {
    // 오류 글이 화면 밖(스크롤 아래·위)이면 보이는 곳까지 끌어온다(2026-11-10).
    if (text != null) Text(text, color = Paper.error, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp).showWhenAppears(text))
}

/** 처음 나타날 때(또는 [key]가 바뀔 때) 스크롤해서 화면 안으로 들인다. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.showWhenAppears(key: Any): Modifier {
    val requester = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    androidx.compose.runtime.LaunchedEffect(key) {
        kotlinx.coroutines.delay(60)
        runCatching { requester.bringIntoView() }
    }
    return this.bringIntoViewRequester(requester)
}

/** 링크 줄의 빈 칸 자리 pill(2026-11-17): `+ 이름`. 누르면 입력 칸으로 바뀐다. */
@Composable
private fun LinkAddPill(label: String, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(999.dp)).background(Paper.accentSoft)
            .border(1.dp, Paper.accentInk.copy(alpha = 0.18f), RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(start = 9.dp, end = 12.dp, top = 7.dp, bottom = 7.dp)
            .semantics { contentDescription = "$label 적기" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("+", color = Paper.accentInk, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(4.dp))
        Text(label, color = Paper.accentInk, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
