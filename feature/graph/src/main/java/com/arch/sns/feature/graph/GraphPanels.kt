package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
    val bg = com.arch.sns.core.designsystem.ArchColors.paper
    val white = Color(0xFFFFFFFF)
    val ink = com.arch.sns.core.designsystem.ArchColors.ink
    val sub = Color(0xFF6B6862)
    val line = Color(0xFFEFEDE9)
    val chip = Color(0xFFEFEDE9)
    val accent = com.arch.sns.core.designsystem.ArchColors.accent
    val accentInk = com.arch.sns.core.designsystem.ArchColors.accentInk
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

/** 배경 없는 작은 아이콘 버튼(2026-11-15). 누르는 영역은 40dp. */
@Composable
internal fun PlainIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(38.dp).clip(CircleShape).clickable(onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = Paper.sub, modifier = Modifier.size(19.dp)) }
}

/** 원자 보기 나가기(2026-11-15): 나가는 화살표 아이콘만(글자 없음), 하늘색 모깎기 네모로 다른 아이콘과 구분. 카드 왼쪽 맨 앞. */
@Composable
internal fun ExitButton(onClick: () -> Unit) {
    // 완전한 원 대신 모서리를 깎은 네모(2026-11-15): 다른 둥근 버튼과 구분된다.
    Box(
        Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(Paper.accent).clickable(onClick = onClick)
            .semantics { contentDescription = "나가기" },
        contentAlignment = Alignment.Center,
    ) { Icon(GraphIcons.Exit, contentDescription = null, tint = Paper.accentInk, modifier = Modifier.size(16.dp)) }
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
    /** 지울 권한이 없으면 null(공유 묶음의 남의 기록, 2026-11-13). */
    onDelete: (() -> Unit)?,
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
            // 나가기는 왼쪽 맨 앞, 하늘색 원(2026-11-15). 이전 기록 ←은 그 옆.
            ExitButton(onClose)
            if (canBack && !editing) RoundIcon(GraphIcons.Back, "이전 기록", onBack)
            Spacer(Modifier.weight(1f))
            if (!editing) {
                // 2026-11-15: 위치·삭제는 배경 없는 작은 아이콘(보조 동작), ×는 글자 버튼 "나가기"로.
                // 위치·삭제는 붙여서 한 묶음(2026-11-15, 줄 간격 6dp를 빼고 붙임)
                Row {
                    PlainIcon(GraphIcons.Locate, "위치 보기", onLocate)
                    if (onDelete != null) PlainIcon(GraphIcons.Trash, "기록 삭제", onDelete)
                }
            }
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
                Text(block.keyword.ifBlank { "분류" }, color = Paper.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
    /** 고칠 권한이 없으면 null(편집 연필을 숨긴다, 2026-11-13). */
    onEdit: (() -> Unit)?,
    onAddChild: () -> Unit,
    /** 통계 페이지(2026-11-11). */
    onStats: (com.arch.sns.core.domain.graph.StatsScope) -> Unit = {},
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
        // 타이틀 비교로(2026-11-11): 같은 종류에 타이틀이 둘 이상이면 타이틀 아래 작은 칩.
        if (com.arch.sns.core.domain.graph.StatsScope.Kind in remember(graph, block.id) { com.arch.sns.core.domain.graph.StatsPage.scopes(graph, block) }) {
            Row(
                Modifier.padding(bottom = 12.dp).clip(RoundedCornerShape(999.dp)).background(Color(0xFFEEF4F8))
                    .clickable { onStats(com.arch.sns.core.domain.graph.StatsScope.Kind) }.padding(start = 8.dp, end = 10.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(GraphIcons.Chart, contentDescription = null, tint = Paper.accentInk, modifier = Modifier.size(14.dp))
                Text("  @${block.keyword} 타이틀 비교", color = Paper.accentInk, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
        // 기록 사진(2026-11-10): 타이틀 아래 한 줄(대표 먼저). 누르면 크게.
        if (block.photos.isNotEmpty()) SheetPhotos(block)
        Section("총 ${block.fields.size}개", GraphIcons.Edit.takeIf { onEdit != null }, "편집", onEdit ?: {}) {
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
                com.arch.sns.core.domain.graph.RecordStats.of(same)?.let { RecordStatsBlock(it) { onStats(com.arch.sns.core.domain.graph.StatsScope.Same) } }
                same.forEach { m -> Item(m, fullDate(m.createdAt) + if (m.id == block.id) " · 지금" else "", onOpen) }
            }
        }
        val parent = graph.parentOf(block)
        // 2026-11-10: 상위·하위의 + 버튼과 상위 바꾸기 연필은 뺀다(상위는 편집에서 바꾼다).
        Section("상위") {
            if (parent != null) Item(parent, no(parent), onOpen) else Empty("상위 기록이 없어요")
        }
        val kids = graph.children[block.id].orEmpty()
        Section("하위 기록 ${kids.size}", action = "통계 ›".takeIf { kids.isNotEmpty() }, onAction = { onStats(com.arch.sns.core.domain.graph.StatsScope.Children) }) {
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
private fun Section(title: String, icon: ImageVector? = null, label: String = "", onIcon: () -> Unit = {}, action: String? = null, onAction: () -> Unit = {}, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Paper.line))
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Paper.sub, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        if (action != null) StatsIconButton(onAction)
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

/**
 * 기록 편집(2026-11-10): 새 기록 화면과 같은 양식 카드를 채워서 쓴다. 종류는 고정.
 * 머리: 왼쪽 "취소"(저장 안 하고 닫기), 가운데 "기록 편집", 오른쪽 "저장".
 */
@Composable
internal fun EditorContent(
    draft: EditDraft,
    graph: ConnectionGraph,
    vm: GraphViewModel,
) {
    Column(Modifier.fillMaxWidth().fillMaxHeight()) {
        Box(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 8.dp)) {
            Text(
                "취소",
                color = Paper.sub,
                fontSize = 15.sp,
                modifier = Modifier.align(Alignment.CenterStart).clip(RoundedCornerShape(8.dp)).clickable(onClick = vm::discardEdit).padding(horizontal = 10.dp, vertical = 8.dp),
            )
            Text("기록 편집", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.Center))
            Pill(
                if (draft.saving) "저장 중" else "저장", Paper.accent, Paper.accentInk, { if (!draft.saving) vm.save() },
                Modifier.align(Alignment.CenterEnd), enabled = draft.title.isNotBlank(),
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Paper.line))
        // 이름이나 상위를 바꿨는데 같은 기록이 더 있으면 한 번만 묻는다(2026-11-16).
        draft.sameAsk?.let { n ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = vm::cancelSame,
                title = { Text("다른 시간대의 같은 기록들도 한번에 바꿀까요?", fontSize = 16.sp) },
                text = { Text("같은 기록이 ${n}개 있어요. 아니오를 고르면 이 기록만 바뀌고 같은 기록에서 빠져요.", fontSize = 13.sp, lineHeight = 19.sp) },
                confirmButton = { androidx.compose.material3.TextButton(onClick = { vm.saveSame(all = true) }) { Text("예") } },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { vm.saveSame(all = false) }) { Text("아니오") } },
            )
        }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            // 기록 시간(2026-11-16, 상세 보기 날짜 메뉴에서 옮김): 고치는 일은 편집에 모은다. 누르면 기록 시간 바꾸기 창.
            val saved = graph.byId[draft.blockId]
            if (!draft.isNew && saved != null) {
                val at = java.time.Instant.ofEpochMilli(saved.createdAt).atZone(java.time.ZoneId.systemDefault())
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(12.dp)).background(Paper.white)
                        .border(1.dp, Paper.line, RoundedCornerShape(12.dp))
                        .clickable { vm.askTime(draft.blockId) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(GraphIcons.Calendar, contentDescription = null, tint = Paper.accentInk, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("기록 시간", color = Paper.sub, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text("%02d.%02d.%02d %02d:%02d".format(at.year % 100, at.monthValue, at.dayOfMonth, at.hour, at.minute), color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("  ›", color = Paper.sub, fontSize = 14.sp)
                }
            }
            RecordFormCard(
                RecordFormState(
                    graph, draft, keywordLocked = true, keywordEditable = true,
                    keywordColorIndex = com.arch.sns.core.domain.graph.KeywordColors.indexOf(draft.keyword, GraphColors.assigned),
                    showColor = draft.colorOpen,
                ),
                vm.form,
            )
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
            "기록은 무엇에 대해 남긴 한 번의 메모예요. 기록끼리 상위나 링크로 이으면 여기에 기록 모음이 생겨요.",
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
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun RecordLine(
    records: List<GraphBlock>,
    current: String,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** 점을 꾹 누르면 그 기록의 시간 바꾸기(2026-11-11). */
    onEditTime: (String) -> Unit = {},
    /** 머리 오른쪽 "통계 ›"(2026-11-11). */
    onStats: (() -> Unit)? = null,
) {
    val i = records.indexOfFirst { it.id == current }.coerceAtLeast(0)
    // 시간대 6개(2026-11-15): 지금 기록은 넷째 자리(앞 3 · 뒤 2), 끝이면 끝에 붙여서. 날짜는 짧게 한 줄.
    val start = (i - 3).coerceIn(0, (records.size - 6).coerceAtLeast(0))
    val shown = records.drop(start).take(6)
    val col = GraphColors.keyword(records.firstOrNull()?.keyword.orEmpty())
    val n = shown.size
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(start = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("총 ${records.size}개", color = GraphColors.label.copy(alpha = 0.85f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
            // "총 N개"와 통계 버튼을 한 줄 양 끝에(2026-11-15): 글자는 첫 점, 버튼은 마지막 점 위
            if (onStats != null) StatsIconButton(onStats, onDark = true)
        }
        // 통계 버튼과 점 줄 사이(2026-11-15)
        Spacer(Modifier.height(8.dp))
        // 점마다 날짜 YYYY.MM.DD(넷보다 많으면 두 줄로 번갈아), 지금 보는 기록은 동그라미 두 개(2026-11-10).
        androidx.compose.ui.layout.Layout(
            content = {
                shown.forEach { b ->
                    val cur = b.id == current
                    Box(
                        Modifier.size(28.dp).clip(CircleShape).combinedClickable(
                            onClickLabel = "이 기록 보기",
                            onLongClickLabel = "기록 시간 바꾸기",
                            onLongClick = { onEditTime(b.id) },
                            onClick = { if (!cur) onOpen(b.id) },
                        ),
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
                        fullDate(b.createdAt).drop(2),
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
            val twoRows = false // 2026-11-15: 6개 + 짧은 날짜(YY.MM.DD)라 한 줄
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

