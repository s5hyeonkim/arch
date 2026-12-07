package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.designsystem.FieldValueSlot
import com.arch.sns.core.designsystem.LocalArchSkin
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.domain.graph.ArchiveNo
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.graph.RecordDetail
import com.arch.sns.core.domain.graph.RecordPath
import com.arch.sns.core.domain.graph.RecordTable

/*
 * 상세 보기 하위 부품(도구 아이콘, 날짜 알약, 항목 셀, 링크 줄·편집 창, 이전·다음 아카이브).
 */

private val Sub get() = Paper.faint

@Composable
internal fun ToolIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit, tint: Color = Sub) {
    Box(
        Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp)) }
}

/**
 * 날짜 알약(2026-11-19): 탭=회차 고르기(둘 이상)만. crumbs와 같음.
 * 언제 고치기는 편집·회차 줄 점 꾹. 회차 하나면 흐린 날짜 글자만.
 */
@Composable
internal fun DatePill(graph: ConnectionGraph, block: GraphBlock, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val all = remember(graph, block.id) { graph.sameRecords(block).ifEmpty { listOf(block) }.reversed() }
    Box {
        val many = all.size > 1
        Row(
            Modifier
                .then(
                    if (many) Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (open) Paper.accent else Paper.chip)
                        .clickable { open = !open }
                        .padding(start = 11.dp, end = 8.dp, top = 5.dp, bottom = 5.dp)
                    else Modifier.padding(vertical = 5.dp),
                )
                .semantics {
                    contentDescription = if (many) "회차 고르기" else "기록 날짜"
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (many) {
                Text("회차", color = if (open) Paper.accentInk else Sub, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(5.dp))
            }
            Text(RecordDetail.shortDate(block.createdAt), color = if (many) Paper.ink else Sub, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            if (many) {
                Text(if (open) " ▴" else " ▾", color = Sub, fontSize = 11.5.sp)
            }
        }
        if (open && many) {
            androidx.compose.ui.window.Popup(
                alignment = Alignment.TopEnd,
                offset = androidx.compose.ui.unit.IntOffset(0, with(androidx.compose.ui.platform.LocalDensity.current) { 34.dp.roundToPx() }),
                onDismissRequest = { open = false },
                properties = androidx.compose.ui.window.PopupProperties(focusable = true),
            ) {
                Column(
                    Modifier.width(212.dp)
                        .shadow(14.dp, RoundedCornerShape(14.dp))
                        // 다크에서는 시트와 같은 색이라 한 단 밝은 칸과 가는 테두리로 떠 보이게(2026-11-18).
                        .clip(RoundedCornerShape(14.dp)).background(if (com.arch.sns.core.designsystem.ArchPaper.dark) Paper.chip else Paper.white)
                        .border(1.dp, Paper.border, RoundedCornerShape(14.dp))
                        .padding(vertical = 6.dp),
                ) {
                    Text(
                        "회차 ${all.size}",
                        color = Paper.sub,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 14.dp, top = 4.dp, bottom = 6.dp),
                    )
                    Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
                        all.forEachIndexed { i, b ->
                            val cur = b.id == block.id
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 6.dp).clip(RoundedCornerShape(12.dp))
                                    .background(if (cur) Paper.accent.copy(alpha = 0.55f) else Color.Transparent)
                                    .clickable { open = false; if (!cur) onPick(b.id) }
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(RecordDetail.shortDate(b.createdAt), color = Paper.ink, fontSize = 15.sp, fontFamily = SerifFamily, fontWeight = if (cur) FontWeight.Bold else FontWeight.Normal)
                                if (i == 0) Text("  최근", color = Paper.accentInk, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.weight(1f))
                                if (cur) Text("✓", color = Paper.accentInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** URL 호스트 아이콘만(2026-11-20). 이름·도메인 글자는 안 씀. [clickable] false면 표 칸처럼 바깥이 누름을 받는다. */
@Composable
internal fun UrlHostIcon(
    url: String,
    onOpen: (String) -> Unit,
    size: Int = 22,
    clickable: Boolean = true,
    tint: Color = Paper.accentInk,
) {
    val raw = url.trim()
    val host = RecordDetail.urlHost(raw)
    val icon = when (host) {
        RecordDetail.UrlHost.Instagram -> GraphIcons.Instagram
        RecordDetail.UrlHost.YouTube -> GraphIcons.YouTube
        RecordDetail.UrlHost.Other -> GraphIcons.Link
    }
    val label = when (host) {
        RecordDetail.UrlHost.Instagram -> "Instagram"
        RecordDetail.UrlHost.YouTube -> "YouTube"
        RecordDetail.UrlHost.Other -> RecordDetail.domainOf(raw).ifBlank { "링크" }
    }
    Icon(
        icon, contentDescription = label,
        tint = tint,
        modifier = Modifier.size(size.dp).clip(RoundedCornerShape(6.dp))
            .then(if (clickable) Modifier.clickable { onOpen(raw) } else Modifier)
            .semantics { contentDescription = label },
    )
}

/** 항목 칸 하나: 위에 이름(11sp 흐리게), 아래 자료형별 값. URL은 이름 아래 호스트 아이콘. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CellView(
    c: RecordDetail.Cell,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier,
    /** false면 URL·장소 탭을 부모가 받음(상세 복사 줄, 2026-11-24). */
    openInside: Boolean = true,
) {
    val skin = LocalArchSkin.current
    val valueFam = if (skin.handValues || skin.fieldValue == FieldValueSlot.Hand) skin.handFamily else skin.titleFamily
    val ink = Paper.ink
    val rule2 = if (com.arch.sns.core.designsystem.ArchPaper.dark) ink.copy(alpha = 0.55f) else ink
    // URL(2026-11-20 다시): 위에 항목 이름, 아래 주소 대신 호스트 아이콘.
    if (c.kind == "url") {
        Column(modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.End) {
            Text(c.key, color = Sub, fontSize = 11.5.sp, modifier = Modifier.align(Alignment.Start))
            Spacer(Modifier.height(4.dp))
            UrlHostIcon(c.field["value"].toString(), onOpenUrl, clickable = openInside)
        }
        return
    }
    // 오른쪽 정렬(2026-11-20): 이름은 왼쪽 위, 값은 오른쪽 끝(긴 글도 오른쪽 맞춤).
    Column(modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.End) {
        Text(c.key, color = Sub, fontSize = 11.5.sp, modifier = Modifier.align(Alignment.Start))
        Spacer(Modifier.height(4.dp))
        when (c.kind) {
            "score" -> Row(verticalAlignment = Alignment.Bottom) {
                Text(c.text.substringBefore(" /"), color = ink, fontSize = 26.sp, fontFamily = valueFam, fontWeight = FontWeight.Bold)
                Text(" / " + c.text.substringAfter("/ ", "5"), color = Sub, fontSize = 13.sp, modifier = Modifier.padding(bottom = 4.dp))
            }
            "items" -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ((c.field["value"] as? List<*>).orEmpty()).mapNotNull { it?.toString()?.takeIf { s -> s.isNotBlank() } }.forEach { v ->
                    Text(v, color = ink, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(Paper.chip).padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }
            "check" -> {
                // 체크(2026-11-16): 글자 없이 상자만. 네면 채운 상자에 ✓, 아니요면 빈 상자.
                val yes = GraphWire.checkOf(c.field["value"])
                Box(
                    Modifier.size(22.dp).clip(RoundedCornerShape(6.dp))
                        .then(if (yes) Modifier.background(ink) else Modifier.border(1.5.dp, Paper.boxLine, RoundedCornerShape(6.dp)))
                        .semantics { contentDescription = if (yes) "네" else "아니요" },
                    contentAlignment = Alignment.Center,
                ) { if (yes) Text("✓", color = Paper.onInk, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            }
            "place" -> {
                val v = c.field["value"] as? Map<*, *>
                val area = ((v?.get("area") as? String) ?: (v?.get("address") as? String))?.takeIf { it.isNotBlank() }
                val url = mapUrlOf(listOf(c.field))
                val placeMod = if (openInside && url != null) {
                    Modifier.clip(RoundedCornerShape(6.dp)).clickable { onOpenUrl(url) }
                } else Modifier
                Column(placeMod, horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(GraphIcons.Locate, contentDescription = null, tint = Paper.accentInk, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(c.text, color = ink, fontSize = 15.sp, fontFamily = valueFam, fontWeight = FontWeight.SemiBold)
                    }
                    if (area != null) Text(area, color = Sub, fontSize = 11.5.sp, modifier = Modifier.padding(top = 2.dp))
                }
            }
            // 테이블 폐기(2026-11-18): 예전 값은 글자처럼(valueText).
            "table", "text" -> {
                val body = if (c.kind == "table") GraphWire.valueText(c.field) else c.text
                if (c.wide || c.kind == "table") {
                    // 인용 줄은 오른쪽 끝으로(글 오른쪽 맞춤).
                    Row(Modifier.height(IntrinsicSize.Min)) {
                        Text(body, color = ink, fontSize = 15.sp, lineHeight = 23.sp, fontFamily = valueFam, fontStyle = FontStyle.Italic, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f, fill = false))
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.width(2.dp).fillMaxHeight().background(rule2))
                    }
                } else {
                    Text(body, color = ink, fontSize = 15.sp, fontFamily = valueFam, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
            }
            else -> Text(c.text, color = ink, fontSize = 17.sp, fontFamily = valueFam, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
    }
}

/** 상세 링크 한 줄: 왼쪽 이름(없으면 빈 칸), 오른쪽에 기록 pill. 누르면 그 기록으로. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LinkPills(label: String, list: List<RecordPath.Note>, onGo: (String) -> Unit, name: Boolean = false) {
    val dark = com.arch.sns.core.designsystem.ArchPaper.dark
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.Top) {
        Text(
            label, color = if (name) Paper.ink else Sub, fontSize = if (name) 12.sp else 11.sp,
            fontWeight = if (name) FontWeight.SemiBold else FontWeight.Normal, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(84.dp).padding(top = 6.dp, end = 8.dp),
        )
        // 오른쪽 정렬(2026-11-20): 항목 값과 같게 기록 pill이 오른쪽 끝에 맞는다.
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            list.forEach { n ->
                val kc = GraphColors.keyword(n.block.keyword)
                val src = remember { MutableInteractionSource() }
                Row(
                    Modifier.pressScale(src).clip(RoundedCornerShape(999.dp)).background(kc.copy(alpha = if (dark) 0.14f else 0.16f))
                        // 다크에서는 밝은 분류 색 테두리가 튀어 낮춘다(2026-11-18).
                        .border(1.dp, kc.copy(alpha = if (dark) 0.32f else 0.45f), RoundedCornerShape(999.dp))
                        .pressClick(src) { onGo(n.block.id) }
                        .padding(start = 9.dp, end = 11.dp, top = 5.dp, bottom = 5.dp)
                        .semantics { contentDescription = "${n.block.title} 기록으로" },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(kc))
                    Spacer(Modifier.width(6.dp))
                    Text(n.block.title, color = Paper.ink, fontSize = 13.sp, fontFamily = SerifFamily, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp))
                }
            }
        }
    }
}

/** 이전·다음 아카이브 한 쪽(한 줄): `‹ 003 광장시장 빈대떡` / `토속촌 삼계탕 005 ›`. 누르면 시트가 그 기록으로. */
@Composable
internal fun FlipLink(arrow: String, n: ArchiveNo.Neighbor, start: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Row(
        Modifier.pressScale(src).widthIn(max = 168.dp).clip(RoundedCornerShape(12.dp)).pressClick(src, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .semantics { contentDescription = (if (start) "이전 아카이브 " else "다음 아카이브 ") + n.block.title },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (start) Text("$arrow ", color = Sub, fontSize = 13.sp)
        if (start) Text(n.no.text + " ", color = Sub, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
        Text(n.block.title, color = Sub, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        if (!start) Text(" " + n.no.text, color = Sub, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
        if (!start) Text(" $arrow", color = Sub, fontSize = 13.sp)
    }
}

/** 한 줄로 그리는 항목(2026-11-18): 숫자·통화·점수·백분율·날짜·체크·URL·짧은 글(16자까지). 리스트·장소·긴 글·예전 테이블은 이름 아래. */
internal fun inlineCell(c: RecordDetail.Cell): Boolean = when (c.kind) {
    // 리스트도 사양표 줄로(2026-11-19): 이름 왼쪽, 칩은 오른쪽 정렬(넘치면 줄바꿈).
    "place", "table" -> false
    "text" -> c.text.length <= 16
    else -> true
}

/**
 * 사양표 한 줄(2026-11-18): 왼쪽 항목 이름(흐리게), 오른쪽 값(오른쪽 정렬). 숫자끼리 오른쪽 끝이 맞는다.
 * 체크는 오른쪽 끝 상자(22dp), 점수는 `4 / 5`, URL은 이름 왼쪽, 오른쪽 호스트 아이콘(누르면 열기, 2026-11-20 다시).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InlineCell(c: RecordDetail.Cell, onOpenUrl: (String) -> Unit, openInside: Boolean = true) {
    val skin = LocalArchSkin.current
    val valueFam = if (skin.handValues || skin.fieldValue == FieldValueSlot.Hand) skin.handFamily else skin.titleFamily
    val ink = Paper.ink
    if (c.kind == "url") {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(c.key, color = Sub, fontSize = 11.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 12.dp))
            UrlHostIcon(c.field["value"].toString(), onOpenUrl, clickable = openInside)
        }
        return
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(c.key, color = Sub, fontSize = 11.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 12.dp))
        when (c.kind) {
            "check" -> {
                val yes = GraphWire.checkOf(c.field["value"])
                // 이름과 한 줄일 때 상자가 위로 떠 보여 위에 4dp를 줘 아래로 내린다(2026-11-24, 글자 중심과 맞춤).
                Box(
                    Modifier.padding(top = 4.dp).size(22.dp).clip(RoundedCornerShape(6.dp))
                        .then(if (yes) Modifier.background(ink) else Modifier.border(1.5.dp, Paper.boxLine, RoundedCornerShape(6.dp)))
                        .semantics { contentDescription = if (yes) "네" else "아니요" },
                    contentAlignment = Alignment.Center,
                ) { if (yes) Text("✓", color = Paper.onInk, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            }
            "score" -> Row(verticalAlignment = Alignment.Bottom) {
                Text(c.text.substringBefore(" /"), color = ink, fontSize = 17.sp, fontFamily = valueFam, fontWeight = FontWeight.Bold)
                Text(" / " + c.text.substringAfter("/ ", "5"), color = Sub, fontSize = 11.5.sp, modifier = Modifier.padding(bottom = 2.dp))
            }
            // 선택 칸(2026-11-19): 옵션 색 칩, 오른쪽 정렬.
            "choice", "choices" -> Box(Modifier.widthIn(max = 240.dp)) {
                ChoiceValueChips(c.field, com.arch.sns.core.domain.graph.ScopeFields.picked(c.field), end = true)
            }
            "items" -> FlowRow(
                Modifier.widthIn(max = 240.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ((c.field["value"] as? List<*>).orEmpty()).mapNotNull { it?.toString()?.takeIf { v -> v.isNotBlank() } }.forEach { v ->
                    Text(v, color = ink, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(Paper.chip).padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }
            else -> Text(
                c.text, color = ink, fontSize = 15.sp, fontFamily = valueFam, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.End,
                modifier = Modifier.widthIn(max = 240.dp),
            )
        }
    }
}

/** 상세 링크 저장: [oldKey] 칸을 빼고 [newKey]로 대상을 씀. 이름 비우면 첫 대상 분류를 씀. 대상 없으면 칸만 뺌. */
internal fun applyDetailLinks(
    block: GraphBlock,
    oldKey: String,
    newKey: String,
    targets: List<GraphBlock>,
): List<Map<String, Any?>> {
    var wire = block.wire
    if (oldKey.isNotBlank()) {
        wire = wire.filterNot { it["key"] == oldKey && GraphWire.kindOf(it) == "block" }
    }
    if (targets.isEmpty()) return wire
    val key = newKey.trim().ifEmpty { targets.first().keyword.trim() }.ifEmpty { return wire }
    val field = RecordTable.linkField(key, targets) ?: return wire
    // 같은 이름 칸이 있으면 덮어씀.
    wire = wire.filterNot { it["key"] == key && GraphWire.kindOf(it) == "block" }
    return wire + field
}

/**
 * 상세 링크 고치기(2026-11-23): 이름(없으면 비움→저장 시 분류) · 대상 칩 · 찾기.
 * 상대만 걸어 둔 줄도 여기서 이름을 붙이면 이 기록에 칸이 생김.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailLinkDialog(
    @Suppress("UNUSED_PARAMETER") graph: ConnectionGraph,
    block: GraphBlock,
    oldKey: String,
    initialTargets: List<GraphBlock>,
    search: (String) -> List<GraphBlock>,
    onDismiss: () -> Unit,
    onSave: (String, List<GraphBlock>) -> Unit,
) {
    var name by remember(oldKey) { mutableStateOf(oldKey) }
    val picked = remember(initialTargets) { mutableStateListOf<GraphBlock>().apply { addAll(initialTargets) } }
    var q by remember { mutableStateOf("") }
    val found = remember(q, picked.toList()) { search(q).filter { f -> f.id != block.id } }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Paper.white,
        title = { Text("링크", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("이름", color = Sub, fontSize = 11.5.sp)
                BasicTextField(
                    value = name,
                    onValueChange = { name = it.take(20) },
                    singleLine = true,
                    textStyle = TextStyle(color = Paper.ink, fontSize = 14.sp),
                    cursorBrush = SolidColor(Paper.ink),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Paper.chip)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .semantics { contentDescription = "링크 이름" },
                    decorationBox = { inner ->
                        Box {
                            if (name.isEmpty()) Text("없으면 비워 두어요", color = Paper.sub, fontSize = 13.sp)
                            inner()
                        }
                    },
                )
                if (picked.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        picked.toList().forEach { t ->
                            LinkChip(t.title, GraphColors.keyword(t.keyword)) { picked.remove(t) }
                        }
                    }
                }
                BasicTextField(
                    value = q,
                    onValueChange = { q = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Paper.ink, fontSize = 13.sp),
                    cursorBrush = SolidColor(Paper.ink),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Paper.chip)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .semantics { contentDescription = "기록 찾기" },
                    decorationBox = { inner ->
                        Box {
                            if (q.isEmpty()) Text("기록 찾기", color = Paper.sub, fontSize = 13.sp)
                            inner()
                        }
                    },
                )
                Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                    found.forEach { f ->
                        val on = picked.any { it.id == f.id }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (on) Paper.accent.copy(alpha = 0.6f) else Color.Transparent)
                                .clickable {
                                    if (on) picked.removeAll { it.id == f.id }
                                    else if (picked.size < 10) picked += f
                                }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(GraphColors.keyword(f.keyword)))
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
            androidx.compose.material3.TextButton(onClick = { onSave(name, picked.toList()) }) {
                Text("저장", color = Paper.accentInk, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) { Text("취소", color = Paper.sub) }
        },
    )
}
