package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import java.time.Instant
import java.time.ZoneId

/** 밝은 테마의 판(카드, 시트, 편집 칸) 색. */
internal object Paper {
    val bg = Color(0xFFFBF9F6)
    val white = Color(0xFFFFFFFF)
    val ink = Color(0xFF1B1C1A)
    val sub = Color(0xFF6B6862)
    val line = Color(0xFFEFEDE9)
    val chip = Color(0xFFEFEDE9)
    val accent = Color(0xFFCDE3EF)
    val accentInk = Color(0xFF1D4A63)
    val error = Color(0xFFD64545)
    val parentTag = Color(0xFFF6EEDF)
    val parentInk = Color(0xFF6B4A1D)
}

internal fun no(b: GraphBlock) = b.archiveNo?.let { "ARCHIVE - No.%03d".format(it) } ?: "새 기록"

internal fun dateText(millis: Long): String {
    if (millis <= 0L) return ""
    val d = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
    val now = java.time.LocalDate.now()
    return if (d.year == now.year) "${d.monthValue}월 ${d.dayOfMonth}일" else "${d.year}.${d.monthValue}.${d.dayOfMonth}"
}

@Composable
internal fun RoundIcon(icon: ImageVector, label: String, onClick: () -> Unit, filled: Boolean = false, size: Int = 32) {
    Box(
        Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(if (filled) Paper.accent else Paper.chip)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (filled) Paper.accentInk else Paper.ink, modifier = Modifier.size(16.dp))
    }
}

/** 원자 보기 위 카드: 도구 줄(← · 편집 · 위치 보기 · ×), 경로(조부모 › 부모 ›), 키워드·번호·글, 타이틀. 버튼 밖을 누르면 블록 시트. */
@Composable
internal fun AtomCard(
    block: GraphBlock,
    path: List<GraphBlock>,
    author: String,
    canBack: Boolean,
    editing: Boolean,
    onBack: () -> Unit,
    onLocate: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    onOpen: (String) -> Unit,
    onSheet: () -> Unit,
    modifier: Modifier = Modifier,
    /** 종류 점을 눌러 색 바꾸기(2026-11-10). */
    onKeywordColor: (Int) -> Unit = {},
) {
    Column(
        modifier
            .shadow(12.dp, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(Paper.bg)
            .clickable(enabled = !editing && !block.id.isEmpty(), onClick = onSheet)
            .semantics { contentDescription = "기록 시트 열기" }
            .padding(bottom = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (canBack && !editing) RoundIcon(GraphIcons.Back, "이전 기록", onBack) else Spacer(Modifier.size(32.dp))
            Spacer(Modifier.weight(1f))
            if (!editing) {
                // 2026-11-10: 편집 버튼은 빼고(블록 시트의 편집으로), 위치 오른쪽에 삭제.
                RoundIcon(GraphIcons.Locate, "위치 보기", onLocate)
                RoundIcon(GraphIcons.Trash, "기록 삭제", onDelete)
                Box(Modifier.width(1.dp).height(18.dp).background(Color(0xFFE3E0DB)))
            }
            RoundIcon(GraphIcons.Close, "닫기", onClose)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Paper.line))
        Column(Modifier.padding(horizontal = 12.dp).padding(top = 10.dp)) {
            if (path.isNotEmpty()) {
                Row(Modifier.padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    path.forEach { p ->
                        Text(p.title, color = Paper.sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 140.dp).clickable(enabled = !editing) { onOpen(p.id) })
                        Text("  ›  ", color = Color(0xFFA8A39B), fontSize = 12.sp)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                KeywordDot(block.keyword, enabled = !editing, onPick = onKeywordColor)
                Text(block.keyword.ifBlank { "키워드" }, color = Paper.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("  ${no(block)}", color = Paper.sub, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text("글 $author", color = Paper.sub, fontSize = 12.sp)
            }
            Text(
                block.title.ifBlank { "새 기록" },
                color = Paper.ink,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = SerifFamily,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/** 블록 시트 내용(명세 순서): 경로, 머리, 타이틀, 칸(총 N개 + 편집), 같은 기록, 상위(+/연필), 하위(+), 링크한 블록, 나를 링크한 블록. */
@Composable
internal fun SheetContent(
    graph: ConnectionGraph,
    block: GraphBlock,
    author: String,
    onOpen: (String) -> Unit,
    onEdit: () -> Unit,
    onParent: () -> Unit,
    onAddChild: () -> Unit,
) {
    val path = graph.ancestors(block).take(2).reversed()
    // 내용이 짧아도 시트가 화면 높이를 갖게 해서, 절반으로 열리고 끌어 올리면 전체 화면이 된다(2026-11-10).
    Column(Modifier.fillMaxWidth().fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
        // ×는 두지 않는다(2026-11-10). 절반이든 전체 화면이든 손잡이를 끌어 내리거나 뒤로 가기로 닫는다.
        if (path.isNotEmpty()) {
            Row(Modifier.padding(top = 6.dp, bottom = 10.dp)) {
                path.forEach { p ->
                    Text(p.title, color = Paper.accentInk, fontSize = 12.sp, modifier = Modifier.clickable { onOpen(p.id) })
                    Text("  ›  ", color = Color(0xFFA8A39B), fontSize = 12.sp)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(block.keyword, color = Paper.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text("  ${no(block)}", color = Paper.sub, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text("글 $author", color = Paper.sub, fontSize = 12.sp)
        }
        Text(block.title, color = Paper.ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, fontFamily = SerifFamily, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
        Section("총 ${block.fields.size}개", GraphIcons.Edit, "편집", onEdit) {
            block.fields.forEach { f ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                    Text(f.key, color = Paper.sub, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.widthIn(min = 72.dp))
                    Text(f.text, color = Paper.ink, fontSize = 14.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                }
            }
        }
        val same = graph.sameRecords(block)
        if (same.isNotEmpty()) {
            Section("같은 기록 ${same.size} · 시간순") {
                // 통계(2026-11-10): 요약 한 줄 + 통계 보기
                com.arch.sns.core.domain.graph.RecordStats.of(same)?.let { RecordStatsBlock(it) }
                same.forEach { m -> Item(m, fullDate(m.createdAt) + if (m.id == block.id) " · 지금" else "", onOpen) }
            }
        }
        val parent = graph.parentOf(block)
        // 2026-11-10: 상위·하위의 + 버튼은 뺀다(상위가 있을 때만 바꾸기 연필).
        Section("상위", if (parent != null) GraphIcons.Edit else null, "상위 기록 바꾸기", onParent) {
            if (parent != null) Item(parent, no(parent), onOpen) else Empty("상위 기록이 없어요")
        }
        val kids = graph.children[block.id].orEmpty()
        Section("하위 기록 ${kids.size}") {
            if (kids.isEmpty()) Empty("하위 기록이 없어요")
            kids.take(12).forEach { Item(it, dateText(it.createdAt), onOpen) }
            if (kids.size > 12) Empty("외 ${kids.size - 12}개")
        }
        val out = graph.linkTargets(block)
        if (out.isNotEmpty()) Section("이 기록이 가리키는 기록") { out.forEach { (b, k) -> Item(b, "#$k", onOpen) } }
        val inn = graph.linkedFrom[block.id].orEmpty()
        if (inn.isNotEmpty()) Section("이 기록을 가리키는 기록 ${inn.size}") { inn.take(12).forEach { (b, k) -> Item(b, "#$k", onOpen) } }
    }
}

@Composable
private fun Section(title: String, icon: ImageVector? = null, label: String = "", onIcon: () -> Unit = {}, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Paper.line))
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Paper.sub, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        if (icon != null) {
            Box(Modifier.size(32.dp).clip(CircleShape).clickable(onClick = onIcon).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = Paper.sub, modifier = Modifier.size(14.dp))
            }
        }
    }
    content()
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun Item(b: GraphBlock, right: String, onOpen: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onOpen(b.id) }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(GraphColors.keyword(b.keyword)))
        Text("${b.keyword} ${b.title}", color = Paper.ink, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp).weight(1f))
        Text(right, color = Paper.sub, fontSize = 12.sp)
    }
}

@Composable
private fun Empty(text: String) = Text(text, color = Paper.sub, fontSize = 13.sp, modifier = Modifier.padding(vertical = 4.dp))

/** 편집 칸(블록 모드와 같은 규칙). 링크 칸은 고른 블록이 칩으로 쌓이고 뒤 입력칸으로 더 찾는다. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditorContent(
    draft: EditDraft,
    graph: ConnectionGraph,
    vm: GraphViewModel,
) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
        if (draft.confirmDiscard) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(12.dp)).background(Paper.ink).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("고친 내용을 버릴까요?", color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Pill("버리기", Paper.error, Color.White, vm::discardEdit)
                Spacer(Modifier.width(6.dp))
                Pill("계속 고치기", Paper.white, Paper.ink, vm::keepEditing)
            }
        }
        if (draft.isNew) {
            Label("키워드")
            Field(draft.keyword, "@키워드", vm::editKeyword, bad = draft.errorKey == "@", big = false)
            if (draft.errorKey == "@") FieldError(draft.error)
        }
        Label("타이틀 · 필수")
        Field(draft.title, "타이틀을 적어야 저장돼요", vm::editTitle, bad = draft.errorKey == "title", big = true)
        if (draft.errorKey == "title") FieldError(draft.error)
        // 상위는 타이틀 아래 따로 한 줄(새 기록과 같게, 관계 이름 없음, 2026-11-10).
        draft.rows.forEachIndexed { i, r -> if (r.kind == "parent") ParentEditLine(i, r, draft, graph, vm) }
        draft.rows.forEachIndexed { i, r ->
            if (r.kind == "parent") return@forEachIndexed
            val bad = draft.errorKey != null && draft.errorKey == r.key.trim()
            val valueFocus = remember { androidx.compose.ui.focus.FocusRequester() }
            Column(
                Modifier.fillMaxWidth()
                    .background(if (draft.active == i) Paper.accent.copy(alpha = 0.35f) else Color.Transparent)
                    .padding(vertical = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("#", color = Color(0xFF8E8A84), fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.width(84.dp)) {
                        Field(
                            r.key, if (r.kind == "parent") "관계 이름" else "키",
                            { typed ->
                                if (r.isLink) vm.editKey(i, typed) else {
                                    // `키: 값`을 치면 나누고 값 칸으로(2026-11-10).
                                    val (row, split) = typedKey(r, typed, graph, draft.keyword, otherKeys(draft, i))
                                    vm.editRow(i, row)
                                    if (split && !isExtraKind(row.kind)) runCatching { valueFocus.requestFocus() }
                                }
                            },
                            bad = bad, onFocus = { vm.focusRow(i, PART_KEY) },
                        )
                    }
                    // 자료형 고르기 판(새 블록과 같은 모양, 2026-11-10). 링크가 아닌 칸만.
                    if (!r.isLink) {
                        Spacer(Modifier.width(6.dp))
                        KindChip(r.kind) { vm.editKind(i, it) }
                    }
                    if (r.isLink) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (r.kind == "parent") "상위" else "기록",
                            color = if (r.kind == "parent") Paper.parentInk else Paper.accentInk,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(if (r.kind == "parent") Paper.parentTag else Color(0xFFEEF4F8)).padding(horizontal = 6.dp, vertical = 3.dp),
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.weight(1f)) {
                        when {
                            r.isLink -> FlowRow(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Paper.white).border(1.dp, Color(0xFFE3E0DB), RoundedCornerShape(8.dp)).padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                r.targets.mapNotNull { graph.byId[it] }.forEach { t ->
                                    Row(
                                        Modifier.clip(RoundedCornerShape(999.dp)).background(Color(0xFFEEF4F8)).padding(start = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(Modifier.size(6.dp).clip(CircleShape).background(GraphColors.keyword(t.keyword)))
                                        Text(" ${t.keyword} ${t.title}", color = Paper.accentInk, fontSize = 12.sp, maxLines = 1)
                                        Text("×", color = Paper.sub, modifier = Modifier.clickable { vm.removeTarget(i, t.id) }.padding(horizontal = 6.dp))
                                    }
                                }
                                val room = if (r.kind == "parent") r.targets.isEmpty() else r.targets.size < 10
                                if (room) {
                                    Box(Modifier.widthIn(min = 90.dp)) {
                                        Field(r.text, if (r.targets.isEmpty()) "@키워드 타이틀로 찾기" else "기록 더 찾기", { vm.editText(i, it) }, plain = true, onFocus = { vm.focusRow(i) })
                                    }
                                }
                            }
                            isExtraKind(r.kind) -> ExtraValueEditor(r, { vm.editRow(i, it) }, { vm.focusRow(i, PART_VALUE) }, recentPlaces(graph, r))
                            r.kind == "date" -> Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) { DateTypingField(r.text, { vm.editText(i, it) }, { vm.focusRow(i, PART_VALUE) }) }
                                DateButton(r.text) { vm.editText(i, it) }
                            }
                            r.kind == "money" -> Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) { Field(r.text, "예: 18000", { vm.editText(i, it) }, onFocus = { vm.focusRow(i, PART_VALUE) }, focusRequester = valueFocus) }
                                CodeChip(r.code) { c -> vm.editRow(i, r.copy(code = c)) }
                            }
                            r.editable -> Field(r.text, "값", { vm.editText(i, it) }, onFocus = { vm.focusRow(i, PART_VALUE) }, focusRequester = valueFocus)
                            else -> Text(r.text, color = Paper.sub, fontSize = 13.sp, modifier = Modifier.padding(8.dp))
                        }
                    }
                    Text("×", color = Color(0xFF8E8A84), fontSize = 18.sp, modifier = Modifier.clickable { vm.removeRow(i) }.padding(horizontal = 8.dp))
                }
                if (bad) FieldError(draft.error, start = 18.dp)
                if (!r.isLink) {
                    KeyHints(i, r, draft, graph, draft.keyword) { vm.editRow(i, it) }
                    ValueHints(i, r, draft, graph) { vm.editRow(i, it) }
                }
                if (r.isLink && draft.active == i && r.text.isNotBlank()) {
                    val q = ConnectionGraph.normalize(r.text.removePrefix("@"))
                    val found = graph.blocks.asSequence()
                        .filter { it.id != draft.blockId && it.id !in r.targets }
                        .filter { ConnectionGraph.normalize(it.keyword + it.title).contains(q) || ConnectionGraph.normalize(it.title).contains(q) }
                        .take(5)
                        .toList()
                    if (found.isEmpty()) Text(NO_RECORD, color = Paper.error, fontSize = 12.sp, modifier = Modifier.padding(start = 18.dp, top = 4.dp))
                    found.forEach { c ->
                            Row(Modifier.fillMaxWidth().clickable { vm.pickTarget(i, c.id) }.padding(start = 18.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(GraphColors.keyword(c.keyword)))
                                Text(" ${c.keyword} ${c.title}", color = Paper.ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                Text(no(c), color = Paper.sub, fontSize = 11.sp)
                            }
                        }
                }
                if (r.isLink && r.targets.isEmpty() && r.text.isNotBlank() && draft.active != i) {
                    Text("확인 안 됨: 후보에서 고르지 않았어요", color = Color(0xFF8E8A84), fontSize = 11.sp, modifier = Modifier.padding(start = 18.dp, top = 4.dp))
                }
                if (r.kind != "parent" && !r.editable) {
                    Text("이 자료형은 마이 프로필의 기록 편집에서 고쳐요", color = Color(0xFF8E8A84), fontSize = 11.sp, modifier = Modifier.padding(start = 18.dp, top = 2.dp))
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Paper.line))
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Dashed("+ 칸 추가", Modifier.weight(1f)) { vm.addRow("text") }
            Dashed("+ 기록 링크 칸", Modifier.weight(1f)) { vm.addRow("block") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("취소", Paper.chip, Paper.ink, vm::requestCloseEdit, Modifier.weight(1f))
            Pill(if (draft.saving) "저장 중" else "저장", Paper.accent, Paper.accentInk, { if (!draft.saving) vm.save() }, Modifier.weight(1f), enabled = draft.title.isNotBlank())
        }
    }
}

@Composable
private fun Label(text: String) = Text(text, color = Paper.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))

@Composable
private fun Field(
    value: String,
    hint: String,
    onChange: (String) -> Unit,
    bad: Boolean = false,
    big: Boolean = false,
    plain: Boolean = false,
    onFocus: () -> Unit = {},
    focusRequester: androidx.compose.ui.focus.FocusRequester? = null,
) {
    val style = if (big) TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, fontFamily = SerifFamily, color = Paper.ink) else TextStyle(fontSize = 13.sp, color = Paper.ink)
    val shape = RoundedCornerShape(8.dp)
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = style,
        cursorBrush = SolidColor(Paper.ink),
        modifier = Modifier.fillMaxWidth()
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .then(
                if (plain || big) Modifier else Modifier.clip(shape).background(Paper.white).border(1.dp, if (bad) Paper.error else Color(0xFFE3E0DB), shape),
            )
            .onFocusChanged { if (it.isFocused) onFocus() }
            .padding(horizontal = if (big || plain) 2.dp else 8.dp, vertical = if (big) 6.dp else 7.dp),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Text(hint, style = style.copy(color = Color(0xFF8E8A84), fontWeight = FontWeight.Normal))
                inner()
            }
        },
    )
    if (big) Box(Modifier.fillMaxWidth().height(1.dp).background(if (bad) Paper.error else Color(0xFFE3E0DB)))
}

@Composable
internal fun Pill(text: String, bg: Color, fg: Color, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(
        modifier.graphicsLayer { alpha = if (enabled) 1f else 0.4f }.clip(RoundedCornerShape(10.dp)).background(bg).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = fg, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
}

@Composable
private fun Dashed(text: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(10.dp)).border(1.dp, Color(0xFFCFCBC4), RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Paper.ink, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1) }
}

/** 찾기 칸: 검색어, 닫기, 경로(`복숭아 › @시음 › #노즈`). */
@Composable
internal fun SearchBar(q: SearchState, onQuery: (String) -> Unit, onBack: (Int) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.shadow(12.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp)).background(Paper.bg).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(GraphIcons.Search, contentDescription = null, tint = Paper.sub, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) { Field(q.query, "검색어를 입력해주세요.", onQuery, plain = true) }
            Pill("닫기", Paper.chip, Paper.ink, onClose)
        }
    }
}

/** 빈 상태: 문구와 블록 만들기 버튼만. */
@Composable
internal fun EmptyState(onCreate: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("첫 기록을 만들어 보세요", color = GraphColors.label, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, fontFamily = SerifFamily)
        Text(
            "기록은 무엇에 대해 남긴 한 번의 메모예요. 기록끼리 상위나 링크로 이으면 여기에 무리가 생겨요.",
            color = GraphColors.muted,
            fontSize = 13.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 280.dp),
        )
        Box(
            Modifier.padding(top = 6.dp).clip(RoundedCornerShape(999.dp)).background(Paper.bg).clickable(onClick = onCreate).padding(horizontal = 18.dp, vertical = 10.dp),
        ) { Text("기록 만들기", color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
    }
}

/** 같은 기록 시간 줄(원자 보기 아래). 처음·마지막·지금만 날짜. */
@Composable
internal fun RecordLine(records: List<GraphBlock>, current: String, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val i = records.indexOfFirst { it.id == current }.coerceAtLeast(0)
    val start = (i - 4).coerceIn(0, (records.size - 8).coerceAtLeast(0))
    val shown = records.drop(start).take(8)
    val col = GraphColors.keyword(records.firstOrNull()?.keyword.orEmpty())
    val n = shown.size
    Column(modifier) {
        Text("같은 기록 ${records.size} · 시간순", color = GraphColors.label.copy(alpha = 0.85f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
        // 점마다 날짜 YYYY.MM.DD(넷보다 많으면 두 줄로 번갈아), 지금 보는 기록은 동그라미 두 개(2026-11-10).
        androidx.compose.ui.layout.Layout(
            content = {
                shown.forEach { b ->
                    val cur = b.id == current
                    Box(
                        Modifier.size(28.dp).clip(CircleShape).clickable(enabled = !cur) { onOpen(b.id) },
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.foundation.Canvas(Modifier.size(28.dp)) {
                            val c = center
                            drawCircle(if (cur) col else col.copy(alpha = 0.6f), (if (cur) 5f else 4f) * density, c)
                            if (cur) {
                                drawCircle(Color.White, 8.5f * density, c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.3f * density))
                                drawCircle(Color.White.copy(alpha = 0.55f), 12.5f * density, c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.3f * density))
                            }
                        }
                    }
                }
                shown.forEach { b ->
                    val cur = b.id == current
                    Text(
                        fullDate(b.createdAt),
                        color = if (cur) Color(0xFFF4F6FB) else GraphColors.muted,
                        fontSize = 10.sp,
                        fontWeight = if (cur) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            },
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp).drawBehind {
                val y = 14.dp.toPx()
                drawLine(col.copy(alpha = 0.45f), androidx.compose.ui.geometry.Offset(14.dp.toPx(), y), androidx.compose.ui.geometry.Offset(size.width - 14.dp.toPx(), y), 1.dp.toPx())
            },
        ) { ms, c ->
            val w = c.maxWidth
            val loose = androidx.compose.ui.unit.Constraints()
            val dots = ms.take(n).map { it.measure(loose) }
            val labels = ms.drop(n).map { it.measure(loose) }
            val pad = 14.dp.roundToPx()
            fun x(k: Int) = if (n == 1) w / 2 else pad + (w - 2 * pad) * k / (n - 1)
            val dotH = 28.dp.roundToPx()
            val row = labels.maxOfOrNull { it.height } ?: 0
            val twoRows = n > 4
            val h = dotH + row * (if (twoRows) 2 else 1) + 2.dp.roundToPx()
            layout(w, h) {
                dots.forEachIndexed { k, p -> p.place(x(k) - p.width / 2, 0) }
                labels.forEachIndexed { k, p ->
                    val lx = (x(k) - p.width / 2).coerceIn(0, (w - p.width).coerceAtLeast(0))
                    p.place(lx, dotH + (if (twoRows && k % 2 == 1) row else 0))
                }
            }
        }
    }
}

/** 같은 기록의 날짜: YYYY.MM.DD(2026-11-10). */
internal fun fullDate(millis: Long): String {
    if (millis <= 0L) return ""
    val d = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
    return "%04d.%02d.%02d".format(d.year, d.monthValue, d.dayOfMonth)
}

/** 편집 칸의 상위 줄: 굵은 "상위" · 속할 기록 찾기(하나) · "선택". 관계 이름은 받지 않는다(2026-11-10). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ParentEditLine(i: Int, r: EditRow, draft: EditDraft, graph: ConnectionGraph, vm: GraphViewModel) {
    val bad = draft.errorKey == PARENT_SLOT || (r.key.isNotBlank() && draft.errorKey == r.key.trim())
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.width(88.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("상위", color = if (bad) Paper.error else Paper.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(" 선택", color = Color(0xFFA09C95), fontSize = 10.sp)
        }
        FlowRow(
            Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(Paper.white).border(1.dp, if (bad) Paper.error else Color(0xFFE3E0DB), RoundedCornerShape(8.dp)).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            r.targets.mapNotNull { graph.byId[it] }.forEach { t ->
                Row(Modifier.clip(RoundedCornerShape(999.dp)).background(Color(0xFFEEF4F8)).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(GraphColors.keyword(t.keyword)))
                    Text(" ${t.keyword} ${t.title}", color = Paper.accentInk, fontSize = 12.sp, maxLines = 1)
                    Text("×", color = Paper.sub, modifier = Modifier.clickable { vm.removeTarget(i, t.id) }.padding(horizontal = 6.dp))
                }
            }
            if (r.targets.isEmpty()) {
                Box(Modifier.widthIn(min = 120.dp)) {
                    Field(r.text, "예: 독서 · 헤르만 헤세 읽기", { vm.editText(i, it) }, plain = true, onFocus = { vm.focusRow(i) })
                }
            }
        }
    }
    if (draft.active == i && r.text.isNotBlank() && r.targets.isEmpty()) {
        val q = ConnectionGraph.normalize(r.text.removePrefix("@"))
        val found = graph.blocks.asSequence()
            .filter { it.id != draft.blockId }
            .filter { ConnectionGraph.normalize(it.keyword + it.title).contains(q) || ConnectionGraph.normalize(it.title).contains(q) }
            .take(5)
            .toList()
        if (found.isEmpty()) Text(NO_RECORD, color = Paper.error, fontSize = 12.sp, modifier = Modifier.padding(start = 88.dp, top = 4.dp))
        found.forEach { c ->
                Row(Modifier.fillMaxWidth().clickable { vm.pickTarget(i, c.id) }.padding(start = 88.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(GraphColors.keyword(c.keyword)))
                    Text(" ${c.keyword} ${c.title}", color = Paper.ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text(no(c), color = Paper.sub, fontSize = 11.sp)
                }
            }
    }
    if (bad) draft.error?.let { Text(it, color = Paper.error, fontSize = 12.sp, modifier = Modifier.padding(start = 88.dp, top = 2.dp)) }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Paper.line))
}

/** 칸 밑 빨간 오류 글(2026-11-10). 저장 못 하는 이유는 늘 원인 칸 밑에 둔다. */
@Composable
private fun FieldError(text: String?, start: androidx.compose.ui.unit.Dp = 0.dp) {
    if (text == null) return
    Text(text, color = Paper.error, fontSize = 12.sp, modifier = Modifier.padding(start = start, top = 4.dp))
}
