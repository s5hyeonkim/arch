package com.arch.sns.feature.graph

import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.drawBehind
import com.arch.sns.core.domain.graph.ArchiveNo
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.widthIn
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

private val Sub get() = Paper.faint
private val Rule get() = Paper.line

@Composable
internal fun DetailSheet(
    graph: ConnectionGraph,
    block: GraphBlock,
    /** 크레딧 `글 sohyeon`. null이면 숨김(내 기록이고 공유 모음 밖). */
    author: String?,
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
    onOpenUrl: (String) -> Unit,
    /** 같은 분류 이전·다음 아카이브로 시트를 넘기기(2026-11-18). */
    onFlip: (String) -> Unit = {},
    /** 다른 SNS로 이미지 카드 공유(2026-11-18). null이면 버튼 없음(내 기록만). 값은 카드 크레딧. */
    shareCredit: String? = null,
) {
    var shareOpen by remember(block.id) { mutableStateOf(false) }
    if (shareOpen) RecordShareDialog(graph, block, shareCredit) { shareOpen = false }
    val parent = graph.parentOf(block)
    // 항목은 한 줄에 하나(2026-11-18): 짧은 값은 이름 왼쪽·값 오른쪽 한 줄, 긴 글·리스트·장소·테이블은 이름 아래.
    // 선택 칸은 옵션·색 정의를 조상에서 붙여 둔다(자손 칸에는 값만 있어서, 2026-11-19).
    val cells = remember(block, graph) {
        RecordDetail.cells(block).map { c ->
            if (c.kind !in com.arch.sns.core.domain.graph.ScopeFields.choiceKinds) c
            else {
                val def = com.arch.sns.core.domain.graph.ScopeFields.defFor(graph, block, c.key)
                if (def == null) c else c.copy(field = c.field + ("type" to def["type"]))
            }
        }
    }
    val notes = remember(graph, block.id) { RecordPath.notes(graph, block, max = 20) }
    val ink = Paper.ink
    val dark = com.arch.sns.core.designsystem.ArchPaper.dark
    /** 굵은 먹색 줄(인용 줄). 다크는 조금 낮춘다(2026-11-18). */
    val rule2 = if (dark) ink.copy(alpha = 0.55f) else ink
    val kc = GraphColors.keyword(block.keyword)
    // 아카이브 번호(같은 기록은 같은 번호, 회차 `-2`)와 같은 분류 이전·다음 대상(2026-11-18).
    val archive = remember(graph, block.id) { ArchiveNo.label(graph, block) }
    val (prevNo, nextNo) = remember(graph, block.id) { ArchiveNo.neighbors(graph, block) }
    // 옆으로 밀어 넘기기: 손가락을 따라 조금 움직이고, 72dp를 넘겨 놓으면 넘김.
    val density = androidx.compose.ui.platform.LocalDensity.current
    val flipAt = with(density) { 72.dp.toPx() }
    var dragX by remember(block.id) { mutableStateOf(0f) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    // 내용이 짧아도 시트가 화면 높이를 갖게 해서, 절반으로 열리고 위로 끌어 올리면 전체 화면이 된다(2026-11-16).
    // 넓은 화면은 본문을 최대 640dp로 가운데(2026-11-17).
    Box(
        Modifier.fillMaxWidth().fillMaxHeight()
            // 두 손가락으로 모으면 이전 화면으로(2026-11-18, 표와 같은 손짓). 닫기와 같다.
            .pinchToggle(onOut = {}, onIn = { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.GestureThresholdActivate); onClose() })
            .pointerInput(block.id, prevNo, nextNo) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val to = when {
                            dragX > flipAt -> prevNo
                            dragX < -flipAt -> nextNo
                            else -> null
                        }
                        dragX = 0f
                        if (to != null) {
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.GestureEnd)
                            onFlip(to.block.id)
                        }
                    },
                    onDragCancel = { dragX = 0f },
                ) { ch, dx ->
                    // 넘길 쪽이 없으면 조금만 따라옴.
                    val can = (dx > 0 && prevNo != null) || (dx < 0 && nextNo != null)
                    dragX += if (can) dx else dx * 0.25f
                    ch.consume()
                }
            }
            .graphicsLayer { translationX = dragX * 0.35f; alpha = 1f - (kotlin.math.abs(dragX) / (flipAt * 6)).coerceAtMost(0.25f) }
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
    Column(
        Modifier.widthIn(max = 640.dp).fillMaxWidth()
            // 위쪽 오른편에 분류 색 빛이 번진다(2026-11-18, 우중충하지 않게).
            .drawBehind {
                drawRect(
                    androidx.compose.ui.graphics.Brush.radialGradient(
                        listOf(kc.copy(alpha = if (dark) 0.20f else 0.16f), kc.copy(alpha = 0f)),
                        center = androidx.compose.ui.geometry.Offset(size.width * 0.88f, 150.dp.toPx()),
                        radius = 280.dp.toPx(),
                    ),
                )
            }
            .navigationBarsPadding()
            .padding(start = 22.dp, end = 22.dp, bottom = 28.dp),
    ) {
        // 도구 줄: 왼쪽 나가기(하늘색 둥근 네모), 오른쪽 편집과 휴지통(배경 없는 회색)
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(32.dp).clip(RoundedCornerShape(12.dp)).background(Paper.accent).clickable(onClick = onClose)
                    .semantics { contentDescription = "나가기" },
                contentAlignment = Alignment.Center,
            ) { Icon(GraphIcons.Back, contentDescription = null, tint = Paper.accentInk, modifier = Modifier.size(18.dp)) }
            Spacer(Modifier.weight(1f))
            if (shareCredit != null) ToolIcon(GraphIcons.ShareOut, "SNS로 공유", { shareOpen = true })
            if (onShare != null) ToolIcon(GraphIcons.People, "멤버 초대", onShare)
            // 연필은 하늘빛 먹색, 휴지통은 빨강(2026-11-17, 둘을 다르게).
            if (onEdit != null) ToolIcon(GraphIcons.Edit, "편집", onEdit, Paper.accentInk)
            if (onDelete != null) ToolIcon(GraphIcons.Trash, "삭제", onDelete, Paper.error)
        }
        // 이전·다음 아카이브(2026-11-18 다시): 도구 줄 바로 아래 한 줄. 같은 분류의 대상 번호 순. 옆으로 밀어도 넘어간다.
        if (prevNo != null || nextNo != null) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (prevNo != null) FlipLink("‹", prevNo, start = true) { onFlip(prevNo.block.id) } else Spacer(Modifier.width(1.dp))
                if (nextNo != null) FlipLink("›", nextNo, start = false) { onFlip(nextNo.block.id) }
            }
        }
        // 대표 사진
        block.cover?.let { cover ->
            // 폰은 190dp 안팎, 넓으면 폭의 16:10 비율로 최대 320dp(2026-11-17).
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                val h = (maxWidth * 0.625f).coerceIn(190.dp, 320.dp)
                RemoteImage(
                    if (cover.startsWith("users/")) GraphWire.thumbOf(cover) else cover,
                    Modifier.fillMaxWidth().height(h).clip(RoundedCornerShape(12.dp)),
                    contentDescription = "대표 사진",
                )
            }
            Spacer(Modifier.height(16.dp))
        }
        // 상위 머리글 줄(2026-11-17): 왼쪽 `종로 ›`(누르면 그 기록으로), 오른쪽 끝 `글 sohyeon`. 상위가 없어도 글쓴이는 오른쪽.
        if (parent != null || author != null) Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (parent != null) {
                Text(
                    "${parent.title} ›", color = Paper.accentInk, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).clip(RoundedCornerShape(6.dp)).clickable { onGo(parent.id) }.padding(vertical = 4.dp),
                )
            } else {
                Spacer(Modifier.width(1.dp))
            }
            if (author != null) Text(
                "글 ${author.removePrefix("@")}", color = Sub, fontSize = 11.5.sp, fontStyle = FontStyle.Italic, maxLines = 1,
                modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        // 잡지 윗줄(2026-11-18 다시): 왼쪽은 분류 색 굵은 띠, 오른쪽으로 갈수록 가는 먹색으로 흐려진다.
        Box(
            Modifier.fillMaxWidth().height(3.dp).background(
                androidx.compose.ui.graphics.Brush.horizontalGradient(
                    0f to kc, 0.28f to kc, 0.42f to rule2.copy(alpha = 0.45f), 1f to rule2.copy(alpha = 0.15f),
                ),
            ),
        )
        Spacer(Modifier.height(10.dp))
        // 눈썹·타이틀 뒤에 큰 명조 아카이브 번호(잡지 호수처럼, 분류 색 옅게).
        Box(Modifier.fillMaxWidth()) {
            ArchiveNo.of(graph, block)?.let { no ->
                Text(
                    "%03d".format(no.base), color = kc.copy(alpha = if (dark) 0.16f else 0.22f),
                    fontSize = 96.sp, lineHeight = 96.sp, fontFamily = SerifFamily, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.TopEnd).offset(y = (-14).dp),
                )
            }
            Column {
                // 눈썹 글 줄: 분류 이름 알약(분류 색 옅은 바탕)과 `ARCHIVE NO.004`, 오른쪽 끝 날짜 알약.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        block.keyword, color = ink, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp, maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(kc.copy(alpha = if (dark) 0.26f else 0.32f))
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                    )
                    Text(
                        archive?.let { "  $it" } ?: "",
                        color = Sub, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                    )
                    DatePill(graph, block, onPick)
                }
                Spacer(Modifier.height(10.dp))
                Text(block.title, color = ink, fontSize = 30.sp, lineHeight = 36.sp, fontFamily = SerifFamily, fontWeight = FontWeight.Bold)
            }
        }

        // 항목
        if (cells.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            HorizontalDivider(color = Rule)
            cells.forEach { c ->
                if (inlineCell(c)) InlineCell(c, onOpenUrl) else CellView(c, onOpenUrl, Modifier.fillMaxWidth())
                HorizontalDivider(color = Rule)
            }
        }
        // 하위·링크: 머리글 없이 가는 줄로 나눈 아래 구역(하위 한 줄, 링크 이름마다 한 줄, 받은 링크 한 줄)
        val kids = remember(graph, block.id) { RecordPath.children(graph, block) }
        if (kids.isNotEmpty() || notes.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            HorizontalDivider(color = ink.copy(alpha = 0.35f), thickness = 0.6.dp)
        }
        // 하위 기록(2026-11-18): 엿보기로 열어도 하위가 있는지 보이게. 같은 기록은 하나로, 12개까지, 넘으면 `전체 보기`(그 기록 안으로).
        if (kids.isNotEmpty()) {
            LinkPills("하위 ${kids.size}개", kids.take(12).map { RecordPath.Note("하위", it.latest) }, onGo, name = true)
            if (kids.size > 12) {
                Text(
                    "전체 보기 ›", color = Paper.accentInk, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 84.dp, bottom = 8.dp).clip(RoundedCornerShape(6.dp)).clickable { onGo(block.id) }.padding(vertical = 4.dp),
                )
            }
            HorizontalDivider(color = Rule)
        }
        if (notes.isNotEmpty()) {
            // 링크(2026-11-17 다시): 건 링크는 이름마다 한 줄(왼쪽 링크 이름, 오른쪽에 기록 pill들을 한눈에),
            // 받은 링크는 한 줄(왼쪽 글 `받은 링크`, 오른쪽에 링크한 기록 pill들). 기호는 쓰지 않는다.
            val out = notes.filter { !it.incoming }.groupBy { it.key }
            val inc = notes.filter { it.incoming }
            out.forEach { (key, list) ->
                LinkPills(key, list, onGo, name = true)
                HorizontalDivider(color = Rule)
            }
            if (inc.isNotEmpty()) {
                LinkPills("받은 링크", inc, onGo)
                HorizontalDivider(color = Rule)
            }
        }
    }
    }
}

@Composable
private fun ToolIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit, tint: Color = Sub) {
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
private fun DatePill(graph: ConnectionGraph, block: GraphBlock, onPick: (String) -> Unit) {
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

/** 항목 칸 하나: 위에 이름(11sp 흐리게), 아래 자료형별 값. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CellView(c: RecordDetail.Cell, onOpenUrl: (String) -> Unit, modifier: Modifier) {
    val ink = Paper.ink
    val rule2 = if (com.arch.sns.core.designsystem.ArchPaper.dark) ink.copy(alpha = 0.55f) else ink
    Column(modifier.padding(vertical = 12.dp)) {
        Text(c.key, color = Sub, fontSize = 11.5.sp)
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
                        .then(if (yes) Modifier.background(ink) else Modifier.border(1.5.dp, Paper.boxLine, RoundedCornerShape(6.dp)))
                        .semantics { contentDescription = if (yes) "네" else "아니요" },
                    contentAlignment = Alignment.Center,
                ) { if (yes) Text("✓", color = Paper.onInk, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            }
            "place" -> {
                val v = c.field["value"] as? Map<*, *>
                val area = ((v?.get("area") as? String) ?: (v?.get("address") as? String))?.takeIf { it.isNotBlank() }
                val url = mapUrlOf(listOf(c.field))
                Column(Modifier.clip(RoundedCornerShape(6.dp)).clickable(enabled = url != null) { url?.let(onOpenUrl) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(GraphIcons.Locate, contentDescription = null, tint = Paper.accentInk, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(c.text, color = ink, fontSize = 15.sp, fontFamily = SerifFamily, fontWeight = FontWeight.SemiBold)
                    }
                    if (area != null) Text(area, color = Sub, fontSize = 11.5.sp, modifier = Modifier.padding(start = 20.dp, top = 2.dp))
                }
            }
            "url" -> Text(
                c.text, color = Paper.accentInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { onOpenUrl(c.field["value"].toString().trim()) },
            )
            // 테이블 폐기(2026-11-18): 예전 값은 글자처럼(valueText).
            "table", "text" -> {
                val body = if (c.kind == "table") GraphWire.valueText(c.field) else c.text
                if (c.wide || c.kind == "table") {
                    Row(Modifier.height(IntrinsicSize.Min)) {
                        Box(Modifier.width(2.dp).fillMaxHeight().background(rule2))
                        Spacer(Modifier.width(10.dp))
                        Text(body, color = ink, fontSize = 15.sp, lineHeight = 23.sp, fontFamily = SerifFamily, fontStyle = FontStyle.Italic)
                    }
                } else {
                    Text(body, color = ink, fontSize = 15.sp, fontFamily = SerifFamily)
                }
            }
            else -> Text(c.text, color = ink, fontSize = 17.sp, fontFamily = SerifFamily, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** 상세 링크 한 줄: 왼쪽 링크 이름 또는 `받은 링크`, 오른쪽에 기록 pill(분류 색 점 + 명조 타이틀)들. 누르면 그 기록으로. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun LinkPills(label: String, list: List<RecordPath.Note>, onGo: (String) -> Unit, name: Boolean = false) {
    val dark = com.arch.sns.core.designsystem.ArchPaper.dark
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.Top) {
        // 링크 이름은 먹색 조금 굵게, 대표 글 `받은 링크`는 흐리게(2026-11-17).
        Text(
            label, color = if (name) Paper.ink else Sub, fontSize = if (name) 12.sp else 11.sp,
            fontWeight = if (name) FontWeight.SemiBold else FontWeight.Normal, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(84.dp).padding(top = 6.dp, end = 8.dp),
        )
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
private fun FlipLink(arrow: String, n: ArchiveNo.Neighbor, start: Boolean, onClick: () -> Unit) {
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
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
private fun inlineCell(c: RecordDetail.Cell): Boolean = when (c.kind) {
    "items", "place", "table" -> false
    "text" -> c.text.length <= 16
    else -> true
}

/**
 * 사양표 한 줄(2026-11-18): 왼쪽 항목 이름(흐리게), 오른쪽 값(오른쪽 정렬). 숫자끼리 오른쪽 끝이 맞는다.
 * 체크는 오른쪽 끝 상자(22dp), 점수는 `4 / 5`, URL은 하늘색(누르면 열기).
 */
@Composable
private fun InlineCell(c: RecordDetail.Cell, onOpenUrl: (String) -> Unit) {
    val ink = Paper.ink
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(c.key, color = Sub, fontSize = 11.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 12.dp))
        when (c.kind) {
            "check" -> {
                val yes = GraphWire.checkOf(c.field["value"])
                Box(
                    Modifier.size(22.dp).clip(RoundedCornerShape(6.dp))
                        .then(if (yes) Modifier.background(ink) else Modifier.border(1.5.dp, Paper.boxLine, RoundedCornerShape(6.dp)))
                        .semantics { contentDescription = if (yes) "네" else "아니요" },
                    contentAlignment = Alignment.Center,
                ) { if (yes) Text("✓", color = Paper.onInk, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            }
            "score" -> Row(verticalAlignment = Alignment.Bottom) {
                Text(c.text.substringBefore(" /"), color = ink, fontSize = 17.sp, fontFamily = SerifFamily, fontWeight = FontWeight.Bold)
                Text(" / " + c.text.substringAfter("/ ", "5"), color = Sub, fontSize = 11.5.sp, modifier = Modifier.padding(bottom = 2.dp))
            }
            // 선택 칸(2026-11-19): 옵션 색 칩, 오른쪽 정렬.
            "choice", "choices" -> Box(Modifier.widthIn(max = 240.dp)) {
                ChoiceValueChips(c.field, com.arch.sns.core.domain.graph.ScopeFields.picked(c.field), end = true)
            }
            "url" -> Text(
                c.text, color = Paper.accentInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
                modifier = Modifier.widthIn(max = 220.dp).clip(RoundedCornerShape(6.dp)).clickable { onOpenUrl(c.field["value"].toString().trim()) },
            )
            else -> Text(
                c.text, color = ink, fontSize = 15.sp, fontFamily = SerifFamily, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.End,
                modifier = Modifier.widthIn(max = 240.dp),
            )
        }
    }
}
