package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.FieldDefs
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.graph.OptionColors
import com.arch.sns.core.domain.graph.RecordPath
import com.arch.sns.core.domain.graph.ReorderDrop
import com.arch.sns.core.domain.graph.ScopeFields
import kotlin.math.roundToInt

/*
 * 자료형 추가·관리(2026-11-18, docs/spec/scope-fields.md).
 * 꾹 메뉴 설정 → 자료형 관리(목록) → + 로 추가 절반 시트(2026-11-19).
 */

/** 자료형 관리 전체 화면. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FieldManagePage(block: GraphBlock, state: GraphUiState, vm: GraphViewModel) {
    val graph = state.graph
    val fields = FieldDefs.managed(block.wire)
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Map<String, Any?>?>(null) }
    var deleting by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf<Send?>(null) }
    var conflict by remember { mutableStateOf<Pair<Send, String>?>(null) }
    var dragKey by remember { mutableStateOf<String?>(null) }
    var dragY by remember { mutableFloatStateOf(0f) }
    val rowPx = with(LocalDensity.current) { ROW_H.toPx() }
    val kids = graph.children[block.id].orEmpty()
    val listScroll = rememberScrollState()
    Column(Modifier.fillMaxWidth()) {
        // 상단 바(2026-11-24): 상세와 같은 [PaperTopBar]. 가운데 `자료형 관리`, 오른쪽 편집·삭제. 목록을 내리면 그림자.
        PaperTopBar(
            tint = GraphColors.keyword(block.keyword),
            title = "자료형 관리",
            onBack = vm::closeFields,
            scrolled = listScroll.value > 0,
            centerTitle = true,
            actions = {
                if (state.canEdit(block)) {
                    ToolIcon(GraphIcons.Edit, "편집", { vm.closeFields(); vm.startEdit(full = true, blockId = block.id) }, Paper.accentInk)
                    ToolIcon(GraphIcons.Trash, "삭제", { vm.closeFields(); vm.askDelete(block.id) }, Paper.error)
                } else {
                    Spacer(Modifier.width(34.dp))
                }
            },
        )
        Spacer(Modifier.height(12.dp))
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "@${block.keyword}", color = Paper.onKeyword, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(GraphColors.keyword(block.keyword)).padding(horizontal = 10.dp, vertical = 2.dp),
            )
            Text(block.title, color = Paper.ink, fontSize = 22.sp, fontFamily = SerifFamily, fontWeight = FontWeight.Bold)
            if (kids.isNotEmpty()) Text("하위 기록 ${kids.size}개", color = Paper.faint, fontSize = 11.5.sp)
        }
        HorizontalDivider(color = Paper.line)
        Column(Modifier.weight(1f, fill = false).verticalScroll(listScroll).padding(horizontal = 16.dp)) {
            if (fields.isEmpty()) {
                Text("아직 자료형이 없어요", color = Paper.sub, fontSize = 13.sp, modifier = Modifier.padding(vertical = 20.dp))
            }
            val dragFrom = fields.indexOfFirst { (it["key"] as? String) == dragKey }
            val dragTo = if (dragFrom >= 0) ReorderDrop.indexByDelta(dragFrom, dragY, rowPx, fields.size) else -1
            fields.forEachIndexed { i, f ->
                val key = f["key"] as? String ?: return@forEachIndexed
                val moving = dragKey == key
                val gap = if (dragFrom >= 0 && dragTo >= 0) ReorderDrop.gapSlots(dragFrom, dragTo, i) else 0
                FieldLine(
                    field = f,
                    canUp = graph.ancestors(block).isNotEmpty(),
                    canDown = kids.isNotEmpty(),
                    modifier = Modifier
                        .then(
                            when {
                                moving -> Modifier.zIndex(1f).offset { IntOffset(0, dragY.roundToInt()) }.background(Paper.white)
                                gap != 0 -> Modifier.offset { IntOffset(0, (gap * rowPx * 0.92f).roundToInt()) }
                                else -> Modifier
                            },
                        ),
                    handle = Modifier.pointerInput(key, i, fields.size) {
                        detectDragGestures(
                            onDragStart = { dragKey = key; dragY = 0f },
                            onDragEnd = {
                                val to = ReorderDrop.indexByDelta(i, dragY, rowPx, fields.size)
                                if (to != i) vm.reorderField(block.id, key, to)
                                dragKey = null; dragY = 0f
                            },
                            onDragCancel = { dragKey = null; dragY = 0f },
                        ) { change, amount -> change.consume(); dragY += amount.y }
                    },
                    onEdit = { editing = f },
                    onCopy = { sending = Send(key, Send.Mode.Copy) },
                    onUp = { sending = Send(key, Send.Mode.Up) },
                    onDown = { sending = Send(key, Send.Mode.Down) },
                    onDelete = { deleting = key },
                )
            }
            Box(
                Modifier.padding(top = 12.dp, bottom = 24.dp).fillMaxWidth().height(52.dp).dashed(Paper.boxLine, 14.dp).clickable { adding = true },
                contentAlignment = Alignment.Center,
            ) { Text("+ 자료형 추가", color = Paper.accentInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
        }
    }

    if (adding || editing != null) {
        val old = editing
        ModalBottomSheet(
            onDismissRequest = { adding = false; editing = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Paper.bg,
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
        ) {
            FieldEditor(
                graph = graph,
                keyword = block.keyword,
                initial = old,
                onClose = { adding = false; editing = null },
                onSubmit = { def ->
                    if (old == null) vm.addField(block.id, def)
                    else vm.editField(block.id, old["key"] as? String ?: "", def)
                },
            )
        }
    }
    deleting?.let { key ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            containerColor = Paper.bg,
            title = { Text("'$key' 칸을 지울까요?", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = { Text("이 기록에 적은 값도 함께 지워져요. 하위 기록에 고른 값은 남아요.", color = Paper.sub, fontSize = 13.sp) },
            confirmButton = { Pill("지우기", Paper.error, Paper.onInk, { vm.deleteField(block.id, key); deleting = null }) },
            dismissButton = { Pill("취소", Paper.chip, Paper.ink, { deleting = null }) },
        )
    }
    sending?.let { s ->
        val candidates = when (s.mode) {
            Send.Mode.Up -> graph.ancestors(block)
            Send.Mode.Down -> RecordPath.subtree(graph, block).filter { it.id != block.id }
            Send.Mode.Copy -> graph.blocks.filter { it.id != block.id && state.canEdit(it) }.sortedByDescending { it.updatedAt }
        }
        TargetPickDialog(
            title = when (s.mode) { Send.Mode.Up -> "위 분류로 옮기기"; Send.Mode.Down -> "아래 분류로 옮기기"; Send.Mode.Copy -> "다른 분류에 복사" },
            candidates = candidates,
            searchable = s.mode == Send.Mode.Copy,
            onDismiss = { sending = null },
        ) { to ->
            sending = null
            val ok = vm.sendField(block.id, to.id, s.key, move = s.mode != Send.Mode.Copy, overwrite = false)
            if (!ok) conflict = s to to.id
        }
    }
    conflict?.let { (s, toId) ->
        val to = graph.byId[toId]
        val moving = block.wire.firstOrNull { it["key"] == s.key }
        val existing = to?.wire?.firstOrNull { it["key"] == s.key }
        if (to != null && moving != null && existing != null) ConflictDialog(
            from = block, to = to, moving = moving, existing = existing,
            onCancel = { conflict = null },
            onOverwrite = {
                vm.sendField(block.id, to.id, s.key, move = s.mode != Send.Mode.Copy, overwrite = true)
                conflict = null
            },
        )
    }
}

private val ROW_H: Dp = 68.dp

private data class Send(val key: String, val mode: Mode) {
    enum class Mode { Up, Down, Copy }
}

@Composable
private fun FieldLine(
    field: Map<String, Any?>,
    canUp: Boolean,
    canDown: Boolean,
    modifier: Modifier,
    handle: Modifier,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onDelete: () -> Unit,
) {
    val kind = FieldDefs.kindOf(GraphWire.kindOf(field))
    val choice = kind.code in ScopeFields.choiceKinds
    var menu by remember { mutableStateOf(false) }
    Column(modifier) {
        Row(Modifier.fillMaxWidth().heightIn(min = ROW_H).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(handle.size(32.dp).semantics { contentDescription = "끌어서 순서 바꾸기" }, contentAlignment = Alignment.Center) {
                Icon(GraphIcons.Drag, contentDescription = null, tint = Paper.boxLine, modifier = Modifier.size(18.dp))
            }
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(Paper.chip), contentAlignment = Alignment.Center) {
                Text(kind.mark, color = Paper.sub, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f).padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(field["key"] as? String ?: "", color = Paper.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Text("  ${kind.label}", color = Paper.faint, fontSize = 11.5.sp, maxLines = 1)
                }
                if (choice) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        GraphWire.optionsOf(field).take(3).forEachIndexed { i, o ->
                            Box(Modifier.size(8.dp).clip(CircleShape).background(optionColor(GraphWire.optionColor(field, o, i))))
                        }
                        Text(FieldDefs.summary(field), color = if (ScopeFields.isSubtree(field)) Paper.accentInk else Paper.faint, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    Text(FieldDefs.summary(field), color = Paper.faint, fontSize = 11.5.sp, maxLines = 1)
                }
            }
            Box {
                Box(
                    Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(if (menu) Paper.chip else Color.Transparent)
                        .clickable { menu = true }.semantics { contentDescription = "자료형 메뉴" },
                    contentAlignment = Alignment.Center,
                ) { Icon(GraphIcons.More, contentDescription = null, tint = Paper.sub, modifier = Modifier.size(18.dp)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = Paper.white) {
                    MenuLine(if (choice) "이름과 옵션 고치기" else "고치기") { menu = false; onEdit() }
                    MenuLine("다른 분류에 복사") { menu = false; onCopy() }
                    if (canUp || canDown) HorizontalDivider(color = Paper.line)
                    if (canUp) MenuLine("위 분류로 옮기기") { menu = false; onUp() }
                    if (canDown) MenuLine("아래 분류로 옮기기") { menu = false; onDown() }
                    HorizontalDivider(color = Paper.line)
                    MenuLine("지우기", Paper.error) { menu = false; onDelete() }
                }
            }
        }
        HorizontalDivider(color = Paper.line)
    }
}

@Composable
private fun MenuLine(text: String, color: Color = Paper.ink, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(text, color = color, fontSize = 13.sp) }, onClick = onClick)
}

/** 옮기거나 복사할 기록 고르기. [searchable]이면 찾기 칸. */
@Composable
private fun TargetPickDialog(title: String, candidates: List<GraphBlock>, searchable: Boolean, onDismiss: () -> Unit, onPick: (GraphBlock) -> Unit) {
    var q by remember { mutableStateOf("") }
    val shown = candidates.filter { q.isBlank() || ConnectionGraph.normalize("${it.keyword} ${it.title}").contains(ConnectionGraph.normalize(q)) }.take(40)
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.widthIn(max = 420.dp).heightIn(max = 560.dp).clip(RoundedCornerShape(18.dp)).background(Paper.bg).padding(vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            if (searchable) Box(Modifier.padding(horizontal = 18.dp)) { TextBox(q, "기록 찾기", { q = it }) }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                if (shown.isEmpty()) Text("고를 기록이 없어요", color = Paper.sub, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp))
                shown.forEach { b ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(b) }.padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(GraphColors.keyword(b.keyword)))
                        Text("  ${b.keyword}", color = Paper.sub, fontSize = 12.sp)
                        Text("  ${b.title}", color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Box(Modifier.padding(horizontal = 18.dp)) { Pill("취소", Paper.chip, Paper.ink, onDismiss, Modifier.fillMaxWidth()) }
        }
    }
}

/** 옮길 때 이름 충돌: 덮어쓰기 또는 취소. 덮어쓰면 원래 칸의 옵션은 사라진다. */
@Composable
private fun ConflictDialog(
    from: GraphBlock,
    to: GraphBlock,
    moving: Map<String, Any?>,
    existing: Map<String, Any?>,
    onCancel: () -> Unit,
    onOverwrite: () -> Unit,
) {
    val key = moving["key"] as? String ?: ""
    Dialog(onDismissRequest = onCancel) {
        Column(
            Modifier.widthIn(max = 420.dp).clip(RoundedCornerShape(18.dp)).background(Paper.bg).padding(start = 18.dp, end = 18.dp, top = 22.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("같은 이름 칸이 있어요", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text("$key 칸을 ${to.title}(으)로 보내려는데\n그곳에 $key 칸이 이미 있어요", color = Paper.sub, fontSize = 13.sp, lineHeight = 19.sp, textAlign = TextAlign.Center)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ConflictSide("가져간 칸 (남음)", "${from.title} $key", moving, Paper.accentInk, Modifier.weight(1f), struck = false)
                ConflictSide("원래 있던 칸 (덮어씀)", "${to.title} $key", existing, Paper.error, Modifier.weight(1f), struck = true)
            }
            Text("덮어쓰면 원래 있던 칸의 옵션은 사라지고\n가져간 칸의 옵션만 남아요", color = Paper.faint, fontSize = 11.5.sp, lineHeight = 16.sp, textAlign = TextAlign.Center)
            Pill("덮어쓰기", Paper.accentInk, Paper.onInk, onOverwrite, Modifier.fillMaxWidth())
            Pill("취소", Paper.chip, Paper.ink, onCancel, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ConflictSide(label: String, name: String, field: Map<String, Any?>, tone: Color, modifier: Modifier, struck: Boolean) {
    val opts = GraphWire.optionsOf(field)
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(Paper.white).border(if (struck) 1.dp else 1.5.dp, if (struck) Paper.border else tone, RoundedCornerShape(12.dp)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(label, color = tone, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
        Text(name, color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(FieldDefs.kindOf(GraphWire.kindOf(field)).label, color = Paper.faint, fontSize = 11.5.sp)
        if (opts.isNotEmpty()) Text(
            opts.joinToString(", "), color = if (struck) Paper.faint else Paper.ink, fontSize = 11.5.sp, lineHeight = 16.sp,
            textDecoration = if (struck) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
        )
    }
}

// ── 작은 부품 ──

@Composable
internal fun FieldCard(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Paper.white).border(1.dp, Paper.border, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) { content() }
}

@Composable
internal fun Choice(text: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(32.dp).clip(RoundedCornerShape(999.dp)).background(if (on) Paper.accentInk else Color.Transparent)
            .then(if (on) Modifier else Modifier.border(1.dp, Paper.border, RoundedCornerShape(999.dp)))
            .clickable(onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (on) Paper.onInk else Paper.ink, fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal) }
}

@Composable
internal fun TextBox(value: String, hint: String, onChange: (String) -> Unit, bold: Boolean = false, onDone: (() -> Unit)? = null) {
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = TextStyle(color = Paper.ink, fontSize = 15.sp, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal),
        cursorBrush = SolidColor(Paper.accentInk),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(12.dp)).background(Paper.white)
                    .border(1.dp, Paper.border, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) Text(hint, color = Paper.faint, fontSize = 15.sp)
                inner()
            }
        },
    )
}

internal fun Modifier.dashed(color: Color, radius: Dp): Modifier = drawBehind {
    val r = radius.toPx().coerceAtMost(size.minDimension / 2)
    drawRoundRect(
        color = color,
        cornerRadius = CornerRadius(r, r),
        style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
    )
}

/**
 * 기록 양식의 선택 칸(2026-11-18). 고른 상위에서 물려받은 칸(가까운 조상 우선)과 이 기록의 선택 칸을
 * 옵션 칩으로 고른다. 옵션은 여기서 고치지 않는다(자료형 관리에서).
 */
@Composable
internal fun ChoiceLines(state: RecordFormState, vm: RecordForm) {
    val d = state.draft
    val g = state.graph
    val parent = d.rows.firstOrNull { it.kind == "parent" }?.targets?.firstOrNull()?.let { g.byId[it] }
    val inherited = remember(g, parent?.id) { ScopeFields.inheritedDefs(g, parent) }
    val own = d.rows.withIndex().filter { it.value.kind in ScopeFields.choiceKinds && it.value.key.isNotBlank() }
    val keys = (own.map { it.value.key.trim() } + inherited.mapNotNull { it.second["key"] as? String }).distinct()
    keys.forEach { key ->
        androidx.compose.runtime.key(key) {
            val at = own.firstOrNull { it.value.key.trim() == key }
            val row = at?.value
            val ownDef = row?.original?.takeIf { GraphWire.optionsOf(it).isNotEmpty() }
            val inh = inherited.firstOrNull { it.second["key"] == key }
            val def = ownDef ?: inh?.second ?: row?.original
            if (def != null) {
                val kind = row?.kind ?: GraphWire.kindOf(def)
                val picked = row?.picked.orEmpty()
                ChoicePick(
                    key = key,
                    multi = kind == "choices",
                    def = def,
                    picked = picked,
                    from = if (ownDef == null) inh?.first?.title else null,
                ) { o ->
                    val next = if (kind == "choices") { if (o in picked) picked - o else picked + o } else { if (o in picked) emptyList() else listOf(o) }
                    if (at != null) vm.setRow(at.index, at.value.copy(picked = next)) else vm.appendRow(EditRow(key, kind, picked = next))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoicePick(key: String, multi: Boolean, def: Map<String, Any?>, picked: List<String>, from: String?, onToggle: (String) -> Unit) {
    val options = GraphWire.optionsOf(def)
    // 옵션에서 빠진 값도 고른 채로 보인다(눌러서 뺄 수 있게).
    val shown = options + picked.filter { it !in options }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(key, color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(if (multi) "  여러 개" else "  하나", color = Paper.faint, fontSize = 10.5.sp)
            if (from != null) Text("  ${from}에서 이어진 칸", color = Paper.accentInk, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            shown.forEachIndexed { i, o ->
                val on = o in picked
                val c = optionColor(GraphWire.optionColor(def, o, i))
                Row(
                    Modifier.height(32.dp).clip(RoundedCornerShape(999.dp))
                        .background(if (on) c else Color.Transparent)
                        .border(if (on) 1.5.dp else 1.dp, if (on) Paper.ink.copy(alpha = 0.35f) else Paper.border, RoundedCornerShape(999.dp))
                        .clickable { onToggle(o) }.padding(horizontal = 12.dp)
                        .semantics { contentDescription = if (on) "$o 고름" else o },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!on) { Box(Modifier.size(8.dp).clip(CircleShape).background(c)); Spacer(Modifier.width(6.dp)) }
                    Text(if (on) "$o ✓" else o, color = Paper.ink, fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
    }
}

/**
 * 고른 옵션을 옵션 색 칩으로(2026-11-19, 상세·표). [def]는 옵션·색이 있는 칸 정의(없으면 팔레트 차례).
 * [small]이면 표 칸용(한 줄, 넘치면 `+N`), 아니면 줄바꿈. [end]면 오른쪽 정렬.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChoiceValueChips(def: Map<String, Any?>?, values: List<String>, small: Boolean = false, end: Boolean = false) {
    if (values.isEmpty()) return
    val opts = def?.let { GraphWire.optionsOf(it) }.orEmpty()
    fun colorOf(v: String): Color {
        val i = opts.indexOf(v).let { if (it < 0) opts.size + values.indexOf(v) else it }
        return optionColor(def?.let { GraphWire.optionColor(it, v, i) } ?: OptionColors.defaultFor(i))
    }
    @Composable
    fun Chip(v: String) {
        Text(
            v, color = Paper.ink, fontSize = if (small) 12.sp else 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(colorOf(v))
                .padding(horizontal = if (small) 8.dp else 10.dp, vertical = if (small) 2.dp else 4.dp),
        )
    }
    if (small) {
        val shown = values.take(2)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            shown.forEach { Chip(it) }
            if (values.size > shown.size) Text("+${values.size - shown.size}", color = Paper.sub, fontSize = 11.5.sp)
        }
    } else {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp, if (end) Alignment.End else Alignment.Start),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) { values.forEach { Chip(it) } }
    }
}

/** 리스트 값(2026-11-30). 칸에서 항목 하나하나. 앞뒤 공백 지우고 빈 것 뺌. */
internal fun listItemsOf(field: Map<String, Any?>?): List<String> = when (val v = field?.get("value")) {
    is List<*> -> v.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotEmpty) }
    is String -> v.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    else -> emptyList()
}

/**
 * 리스트 값을 알약으로(2026-11-30). [small]이면 한 줄(표 칸·궤도 띠): 들어가는 만큼 두 개까지 + `+N`.
 * [onSky]면 밤하늘·종이 길 찾기 화면 색(유리 바탕, 화면 글자색), 아니면 종이 시트 색.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun ListValuePills(values: List<String>, small: Boolean = false, onSky: Boolean = false) {
    if (values.isEmpty()) return
    val bg = if (onSky) Glass.copy(alpha = 0.14f) else Paper.chip
    val fg = if (onSky) GraphColors.label else Paper.ink
    val sub = if (onSky) GraphColors.muted else Paper.sub
    @Composable
    fun Pill(v: String) {
        Text(
            v, color = fg, fontSize = if (small) 12.sp else 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(bg)
                .padding(horizontal = if (small) 8.dp else 10.dp, vertical = if (small) 2.dp else 4.dp),
        )
    }
    if (small) {
        val shown = values.take(2)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            shown.forEach { Box(Modifier.widthIn(max = 96.dp)) { Pill(it) } }
            if (values.size > shown.size) Text("+${values.size - shown.size}", color = sub, fontSize = 11.5.sp, maxLines = 1)
        }
    } else {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { values.forEach { Pill(it) } }
    }
}

