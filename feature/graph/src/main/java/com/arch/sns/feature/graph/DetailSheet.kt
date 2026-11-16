package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.graph.RecordDetail
import com.arch.sns.core.domain.graph.RecordPath
import com.arch.sns.core.ui.RemoteImage

/*
 * 상세 보기(2026-11-16, 명세 "기록 시트(상세 보기)"): 가운데 원자를 누르면 아래에서 올라오는 흰 시트, 매거진 한 쪽처럼.
 * 도구 줄(나가기, 편집, 휴지통), 대표 사진, 상위 머리글, 굵은 윗줄, 눈썹 글, 큰 명조 타이틀, 바이라인(글쓴이, 날짜 알약),
 * 항목(머리글 없음), 링크(머리글 없음). 하위 기록, 시간 줄, 이전·다음 아카이브는 두지 않는다. 시트 밖을 누르면 닫힌다.
 */

private val Sub = Color(0xFF8E8A84)
private val Rule = Color(0xFFEFEDE9)

@Composable
internal fun DetailSheet(
    graph: ConnectionGraph,
    block: GraphBlock,
    author: String,
    onClose: () -> Unit,
    /** 고칠 권한이 없으면 null. */
    onEdit: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    /** 맨 위 기록이면 공유(사람 아이콘). 아니면 null. */
    onShare: (() -> Unit)?,
    /** 상위 머리글과 링크를 누르면 그 기록으로. */
    onGo: (String) -> Unit,
    /** 날짜 메뉴에서 같은 기록의 다른 회차를 고르면 시트가 그 회차로. */
    onPick: (String) -> Unit,
    onEditTime: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val parent = graph.parentOf(block)
    val cells = remember(block) { RecordDetail.rows(RecordDetail.cells(block)) }
    val notes = remember(graph, block.id) { RecordPath.notes(graph, block, max = 20) }
    val ink = Paper.ink
    // 내용이 짧아도 시트가 화면 높이를 갖게 해서, 절반으로 열리고 위로 끌어 올리면 전체 화면이 된다(2026-11-16).
    Column(
        Modifier.fillMaxWidth().fillMaxHeight().verticalScroll(rememberScrollState()).navigationBarsPadding()
            .padding(start = 22.dp, end = 22.dp, bottom = 28.dp),
    ) {
        // 도구 줄: 왼쪽 나가기(하늘색 둥근 네모), 오른쪽 편집과 휴지통(배경 없는 회색)
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(Paper.accent).clickable(onClick = onClose)
                    .semantics { contentDescription = "나가기" },
                contentAlignment = Alignment.Center,
            ) { Icon(GraphIcons.Back, contentDescription = null, tint = Paper.accentInk, modifier = Modifier.size(18.dp)) }
            Spacer(Modifier.weight(1f))
            if (onShare != null) ToolIcon(GraphIcons.People, "공유", onShare)
            if (onEdit != null) ToolIcon(GraphIcons.Edit, "편집", onEdit)
            if (onDelete != null) ToolIcon(GraphIcons.Trash, "삭제", onDelete)
        }
        // 대표 사진
        block.cover?.let { cover ->
            RemoteImage(
                if (cover.startsWith("users/")) GraphWire.thumbOf(cover) else cover,
                Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(10.dp)),
                contentDescription = "대표 사진",
            )
            Spacer(Modifier.height(16.dp))
        }
        // 상위 머리글: 누르면 그 기록으로
        if (parent != null) {
            Text(
                "${parent.title} ›", color = Paper.accentInk, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable { onGo(parent.id) }.padding(vertical = 4.dp),
            )
            Spacer(Modifier.height(4.dp))
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(ink))
        Spacer(Modifier.height(10.dp))
        // 눈썹 글: 분류 색 점과 `맛집 — ARCHIVE NO.004`
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(GraphColors.keyword(block.keyword)))
            Spacer(Modifier.width(7.dp))
            Text(
                block.keyword + (block.archiveNo?.let { " — ARCHIVE NO.%03d".format(it) } ?: ""),
                color = Sub, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp, maxLines = 1,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(block.title, color = ink, fontSize = 30.sp, lineHeight = 36.sp, fontFamily = SerifFamily, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        // 바이라인: 왼쪽 `글 sohyeon`, 오른쪽 날짜 알약 `26.11.14 ▾`
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("글 ${author.removePrefix("@")}", color = Sub, fontSize = 12.sp, fontStyle = FontStyle.Italic, modifier = Modifier.weight(1f))
            DatePill(graph, block, onPick, onEditTime)
        }
        // 항목
        if (cells.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            HorizontalDivider(color = Rule)
            cells.forEach { row ->
                if (row.size == 2) {
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        CellView(row[0], onOpenUrl, Modifier.weight(1f).padding(end = 12.dp))
                        Box(Modifier.width(1.dp).fillMaxHeight().padding(vertical = 10.dp).background(Rule))
                        CellView(row[1], onOpenUrl, Modifier.weight(1f).padding(start = 12.dp))
                    }
                } else {
                    CellView(row[0], onOpenUrl, Modifier.fillMaxWidth())
                }
                HorizontalDivider(color = Rule)
            }
        }
        // 링크: 머리글 없이 가는 줄로 나눈 아래 구역, `#링크 이름` 명조 타이틀 분류, 방향 없음
        if (notes.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            HorizontalDivider(color = ink.copy(alpha = 0.35f), thickness = 0.6.dp)
            notes.forEach { n ->
                Row(
                    Modifier.fillMaxWidth().clickable { onGo(n.block.id) }.padding(vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("#${n.key}", color = Sub, fontSize = 11.sp, maxLines = 1, modifier = Modifier.width(76.dp), overflow = TextOverflow.Ellipsis)
                    Text(n.block.title, color = ink, fontSize = 15.sp, fontFamily = SerifFamily, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(n.block.keyword, color = Sub, fontSize = 11.sp, maxLines = 1)
                }
                HorizontalDivider(color = Rule)
            }
        }
    }
}

@Composable
private fun ToolIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = Sub, modifier = Modifier.size(20.dp)) }
}

/**
 * 날짜 알약(2026-11-16 다시): 누르면 알약 아래에 흰 카드. 위는 같은 기록의 회차(최근 것부터, 날짜 명조, 지금 회차는 하늘색 바탕과 ✓,
 * 맨 위 회차에 `최근`), 가는 줄 아래 따로 `기록 시간 바꾸기`(달력 기호, 진한 하늘색). 같은 기록이 하나면 회차 목록 없이 그 줄만.
 */
@Composable
private fun DatePill(graph: ConnectionGraph, block: GraphBlock, onPick: (String) -> Unit, onEditTime: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val all = remember(graph, block.id) { graph.sameRecords(block).ifEmpty { listOf(block) }.reversed() }
    Box {
        Row(
            Modifier.clip(RoundedCornerShape(999.dp)).background(if (open) Paper.accent else Paper.chip).clickable(enabled = all.size > 1) { open = !open }
                .padding(start = 11.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(RecordDetail.shortDate(block.createdAt), color = Paper.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            if (all.size > 1) {
                Text("  ${all.size}회", color = Sub, fontSize = 11.sp)
                Text(if (open) " ▴" else " ▾", color = Sub, fontSize = 11.sp)
            }
        }
        if (open && all.size > 1) {
            androidx.compose.ui.window.Popup(
                alignment = Alignment.TopEnd,
                offset = androidx.compose.ui.unit.IntOffset(0, with(androidx.compose.ui.platform.LocalDensity.current) { 34.dp.roundToPx() }),
                onDismissRequest = { open = false },
                properties = androidx.compose.ui.window.PopupProperties(focusable = true),
            ) {
                Column(
                    Modifier.width(212.dp)
                        .shadow(14.dp, RoundedCornerShape(14.dp))
                        .clip(RoundedCornerShape(14.dp)).background(Paper.white)
                        .padding(vertical = 6.dp),
                ) {
                    if (all.size > 1) {
                        Text("같은 기록 ${all.size}회", color = Sub, fontSize = 11.sp, modifier = Modifier.padding(start = 14.dp, top = 4.dp, bottom = 4.dp))
                        Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
                            all.forEachIndexed { i, b ->
                                val cur = b.id == block.id
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 6.dp).clip(RoundedCornerShape(9.dp))
                                        .background(if (cur) Paper.accent.copy(alpha = 0.55f) else Color.Transparent)
                                        .clickable { open = false; if (!cur) onPick(b.id) }
                                        .padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(RecordDetail.shortDate(b.createdAt), color = Paper.ink, fontSize = 15.sp, fontFamily = SerifFamily, fontWeight = if (cur) FontWeight.Bold else FontWeight.Normal)
                                    if (i == 0) Text("  최근", color = Paper.accentInk, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                                    Spacer(Modifier.weight(1f))
                                    if (cur) Text("✓", color = Paper.accentInk, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 항목 칸 하나: 위에 이름(11sp 흐리게), 아래 자료형별 값. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CellView(c: RecordDetail.Cell, onOpenUrl: (String) -> Unit, modifier: Modifier) {
    val ink = Paper.ink
    Column(modifier.padding(vertical = 12.dp)) {
        Text(c.key, color = Sub, fontSize = 11.sp)
        Spacer(Modifier.height(4.dp))
        when (c.kind) {
            "score" -> Row(verticalAlignment = Alignment.Bottom) {
                Text(c.text.substringBefore(" /"), color = ink, fontSize = 26.sp, fontFamily = SerifFamily, fontWeight = FontWeight.Bold)
                Text(" / " + c.text.substringAfter("/ ", "5"), color = Sub, fontSize = 13.sp, modifier = Modifier.padding(bottom = 4.dp))
            }
            "items" -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ((c.field["value"] as? List<*>).orEmpty()).mapNotNull { it?.toString()?.takeIf { s -> s.isNotBlank() } }.forEach { v ->
                    Text(v, color = ink, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(Paper.chip).padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }
            "check" -> {
                // 체크(2026-11-16): 글자 없이 상자만. 네면 채운 상자에 ✓, 아니요면 빈 상자.
                val yes = GraphWire.checkOf(c.field["value"])
                Box(
                    Modifier.size(22.dp).clip(RoundedCornerShape(6.dp))
                        .then(if (yes) Modifier.background(ink) else Modifier.border(1.5.dp, Color(0xFFB9B4AC), RoundedCornerShape(6.dp)))
                        .semantics { contentDescription = if (yes) "네" else "아니요" },
                    contentAlignment = Alignment.Center,
                ) { if (yes) Text("✓", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            }
            "place" -> {
                val v = c.field["value"] as? Map<*, *>
                val area = ((v?.get("area") as? String) ?: (v?.get("address") as? String))?.takeIf { it.isNotBlank() }
                val url = mapUrlOf(listOf(c.field))
                Column(Modifier.clip(RoundedCornerShape(6.dp)).clickable(enabled = url != null) { url?.let(onOpenUrl) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(GraphIcons.Locate, contentDescription = null, tint = Paper.accentInk, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(c.text, color = ink, fontSize = 15.5.sp, fontFamily = SerifFamily, fontWeight = FontWeight.SemiBold)
                    }
                    if (area != null) Text(area, color = Sub, fontSize = 11.5.sp, modifier = Modifier.padding(start = 20.dp, top = 2.dp))
                }
            }
            "url" -> Text(
                c.text, color = Paper.accentInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable { onOpenUrl(c.field["value"].toString().trim()) },
            )
            "table" -> Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                ((c.field["value"] as? List<*>).orEmpty()).mapNotNull { it as? Map<*, *> }.forEach { r ->
                    Row {
                        Text(r["k"]?.toString().orEmpty(), color = Sub, fontSize = 13.sp, modifier = Modifier.width(96.dp))
                        Text(r["v"]?.toString().orEmpty(), color = ink, fontSize = 13.sp)
                    }
                }
            }
            "text" -> if (c.wide) {
                // 긴 글은 왼쪽 먹색 줄이 있는 기울인 인용
                Row(Modifier.height(IntrinsicSize.Min)) {
                    Box(Modifier.width(2.dp).fillMaxHeight().background(ink))
                    Spacer(Modifier.width(10.dp))
                    Text(c.text, color = ink, fontSize = 15.5.sp, lineHeight = 23.sp, fontFamily = SerifFamily, fontStyle = FontStyle.Italic)
                }
            } else {
                Text(c.text, color = ink, fontSize = 15.5.sp, fontFamily = SerifFamily)
            }
            else -> Text(c.text, color = ink, fontSize = 17.sp, fontFamily = SerifFamily, fontWeight = FontWeight.SemiBold)
        }
    }
}
