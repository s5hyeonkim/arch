package com.arch.sns.feature.graph

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.PlanStatus
import com.arch.sns.core.domain.graph.RecordPath
import com.arch.sns.core.domain.graph.RecordTimeline

/*
 * 타임라인으로 보기(2026-11-17, 명세 "타임라인으로 보기"). 잎만 세로 시간 줄로(2026-11-23).
 * 언제 순·날짜 머리. 왼쪽 시각 → 언제 바꾸기, 줄 → 잎 상세.
 */


internal val TimelineTimeW = 46.dp
/** 시간 글자와 점·사진 칸(2026-11-19 26→36): 원형 사진 26dp 양옆 5dp. 점(12dp)은 양옆 12dp. */
internal val TimelineRailW = 36.dp
private val Planned = StatusColors.planned
private val Held = StatusColors.held

/** 날짜 머리: 굵은 날짜, `오늘`·`내일`·`어제`는 하늘색 pill, 오른쪽으로 가는 선. */
@Composable
internal fun DayHead(d: RecordTimeline.Day, first: Boolean, modifier: Modifier = Modifier, onAdd: (() -> Unit)? = null, onPaste: (() -> Unit)? = null, flip: Flip? = null) {
    // 붙여넣을 기록이 있으면 +가 `새 기록`·`붙여넣기`를 묻는다(2026-11-30).
    val add: (() -> Unit)? = if (onAdd != null && onPaste != null) ({ addMenuFor = d.date }) else onAdd
    AddMenu(d.date, onAdd, onPaste)
    if (tocTimeline()) { TocDayHead(d, first, modifier, add, flip); return }
    Row(
        modifier.fillMaxWidth().padding(top = if (first) 4.dp else 22.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(d.label, color = GraphColors.label, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        if (d.rel != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                d.rel!!,
                color = Paper.accentInk,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(Paper.accent).padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        if (add != null) {
            Spacer(Modifier.width(6.dp))
            // 날짜 옆 +(2026-11-17): 그 날짜로 새 기록. 누르면 살짝 작아짐(2026-11-18).
            val src = remember { MutableInteractionSource() }
            // 주요 버튼(2026-11-18): `오늘` 날짜의 +만 하늘색으로 채움, 다른 날은 테두리만.
            val main = d.rel == "오늘"
            Box(
                Modifier.pressScale(src).size(26.dp).clip(CircleShape)
                    .then(if (main) Modifier.background(Paper.accent) else Modifier.border(1.dp, GraphColors.label.copy(alpha = 0.35f), CircleShape))
                    .pressClick(src, onClick = add)
                    .semantics { contentDescription = "${d.label}에 기록 추가" + if (onPaste != null) " 또는 붙여넣기" else "" },
                contentAlignment = Alignment.Center,
            ) { androidx.compose.material3.Icon(GraphIcons.Plus, contentDescription = null, tint = if (main) Paper.accentInk else GraphColors.label, modifier = Modifier.size(15.dp)) }
        }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f).height(1.dp).background(GraphColors.label.copy(alpha = 0.18f)))
        if (flip != null) { Spacer(Modifier.width(8.dp)); FlipChip(flip) }
    }
}

/** 기록 한 줄: 시각 | 선과 점(또는 도장·폴라로이드) | 타이틀·상태, 요약. 스킨 슬롯으로 겉만(2026-11-23). */
@Composable
internal fun ItemLine(
    e: RecordTimeline.Item,
    more: Boolean,
    onItem: (RecordPath.Group) -> Unit,
    onTime: (String) -> Unit,
    onLink: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** 끄는 동안 시각 자리에 보일 글자(`→ 16:00`). */
    timeText: String? = null,
    /** 있으면 상태 pill을 눌러 바꾼다. */
    onStatus: ((PlanStatus) -> Unit)? = null,
    /** 있으면 오른쪽 `›`: 그 기록 안으로. */
    onEnter: ((RecordPath.Group) -> Unit)? = null,
    /** 다음 일정이면 타이틀 옆 `다음 일정`(2026-11-30). */
    next: Boolean = false,
) {
    // 다이어리 목차 쪽(2026-11-30, 시안 D4).
    if (tocTimeline()) { TocLine(e, onItem, onTime, modifier, timeText, onStatus, onEnter, next); return }
    val skin = com.arch.sns.core.designsystem.LocalArchSkin.current
    val b = e.group.latest
    val c = GraphColors.keyword(b.keyword)
    val line = GraphColors.label.copy(alpha = 0.22f)
    val stamp = skin.dayMark == com.arch.sns.core.designsystem.DayMarkSlot.Stamp
    val polaroid = skin.cover == com.arch.sns.core.designsystem.CoverSlot.Polaroid
    val hand = skin.handValues || skin.fieldValue == com.arch.sns.core.designsystem.FieldValueSlot.Hand
    // 높이를 가장 큰 칸에 맞춰 선이 줄 아래까지 이어지게.
    Row(modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
        Text(
            timeText ?: e.time,
            color = if (timeText != null) Paper.accent else GraphColors.label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = if (stamp) skin.titleFamily else null,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.width(TimelineTimeW).padding(top = 2.dp)
                .clip(RoundedCornerShape(6.dp)).clickable { onTime(b.id) }
                .padding(vertical = 2.dp)
                .semantics { contentDescription = "${e.time}, 언제 바꾸기" },
        )
        // 사진이 있으면 점 대신 작은 원형(또는 폴라로이드) 사진, 누르면 크게 보기(2026-11-19).
        val cover = b.cover
        var viewer by remember(b.id) { mutableStateOf(false) }
        Box(
            Modifier.width(TimelineRailW).fillMaxHeight().drawBehind {
                val x = size.width / 2
                val dotY = (if (cover != null) 26.dp else 11.dp).toPx()
                if (more) drawLine(line, Offset(x, dotY), Offset(x, size.height), strokeWidth = 1.5.dp.toPx())
            },
            contentAlignment = Alignment.TopCenter,
        ) {
            if (cover != null) {
                if (polaroid) {
                    Box(
                        Modifier
                            .padding(top = 2.dp)
                            .clickable { viewer = true }
                            .semantics { contentDescription = "${b.title} 사진 크게 보기" },
                    ) {
                        CalendarCoverThumb(
                            cover = cover,
                            skin = skin,
                            modifier = Modifier
                                .size(width = 28.dp, height = 32.dp)
                                .graphicsLayer { alpha = if (e.status == PlanStatus.Held) 0.6f else 1f },
                        )
                    }
                } else {
                    val ring = when (e.status) {
                        PlanStatus.Planned -> Modifier.border(2.dp, c, CircleShape)
                        PlanStatus.Held -> Modifier.border(1.5.dp, c.copy(alpha = 0.45f), CircleShape)
                        PlanStatus.Done -> Modifier.border(1.5.dp, c, CircleShape)
                    }
                    Box(
                        Modifier.size(26.dp).clip(CircleShape).then(ring)
                            .clickable { viewer = true }
                            .semantics { contentDescription = "${b.title} 사진 크게 보기" },
                    ) {
                        com.arch.sns.core.ui.RemoteImage(
                            cover,
                            Modifier.matchParentSize().graphicsLayer { alpha = if (e.status == PlanStatus.Held) 0.6f else 1f },
                            contentDescription = null,
                            thumb = true,
                        )
                    }
                }
            } else if (stamp) {
                val done = e.status == PlanStatus.Done
                Box(
                    Modifier
                        .padding(top = 2.dp)
                        .size(16.dp)
                        .graphicsLayer { rotationZ = stampTilt(b.id); alpha = if (e.status == PlanStatus.Held) 0.5f else 1f }
                        .clip(CircleShape)
                        .then(
                            if (done) Modifier.background(c.copy(alpha = 0.92f))
                            else Modifier.background(c.copy(alpha = 0.12f)).border(1.5.dp, c, CircleShape),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stampLabel(b.title),
                        color = if (done) com.arch.sns.core.designsystem.ArchPaper.onKeyword else c,
                        fontSize = 7.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = skin.handFamily,
                        maxLines = 1,
                    )
                }
            } else {
                val dot = Modifier.padding(top = 5.dp).size(12.dp).clip(CircleShape)
                when (e.status) {
                    PlanStatus.Planned -> Box(dot.background(GraphColors.canvas).border(2.dp, c, CircleShape))
                    PlanStatus.Held -> Box(dot.background(c.copy(alpha = 0.35f)))
                    PlanStatus.Done -> Box(dot.background(c))
                }
            }
        }
        if (viewer) PhotoViewer(b.photos, title = b.title) { viewer = false }
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { onItem(e.group) }
                .padding(start = 6.dp, end = 6.dp, top = 2.dp, bottom = 16.dp)
                .semantics { contentDescription = "${b.title} 자세히" },
        ) {
            // 지금 화면~잎 윗부모 경로, 그다음 잎 타이틀·항목(2026-11-22·23).
            if (e.underPath != null) {
                Text(
                    e.underPath!!,
                    color = GraphColors.muted,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    softWrap = false,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = if (e.underPath != null) Modifier.padding(top = 2.dp) else Modifier,
            ) {
                Text(
                    b.title,
                    color = GraphColors.label.copy(alpha = if (e.status == PlanStatus.Held) 0.55f else 1f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = if (stamp) skin.titleFamily else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                StatusPill(e.status, onStatus)
                if (next) NextTag()
            }
            // 기간 끝(2026-11-30): `~ 11월 15일 11:00`.
            if (e.until != null) {
                Text(e.until!!, color = GraphColors.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
            }
            if (e.summary != null) {
                Text(
                    e.summary!!,
                    color = GraphColors.muted,
                    fontSize = 13.sp,
                    fontFamily = if (hand) skin.handFamily else null,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            // 항목 한 줄(2026-11-17): 적은 순서대로 흐린 이름과 값, 넘치면 `…`. 어떤 분류든 같다.
            // (2026-11-20) 체크는 네/아니요 대신 체크 상자, URL은 이름 + 주소 대신 호스트 아이콘(누르면 묻고 열기).
            if (e.fields.isNotEmpty()) {
                var askUrl by remember(b.id) { mutableStateOf<String?>(null) }
                val byKey = remember(b.wire) { b.wire.associateBy { (it["key"] as? String).orEmpty().trim() } }
                val inline = HashMap<String, androidx.compose.foundation.text.InlineTextContent>()
                fun box(id: String, w: Int, content: @Composable () -> Unit) {
                    inline[id] = androidx.compose.foundation.text.InlineTextContent(
                        androidx.compose.ui.text.Placeholder(w.sp, 16.sp, androidx.compose.ui.text.PlaceholderVerticalAlign.TextCenter),
                    ) { content() }
                }
                // 리스트 알약(2026-11-30): 글자 폭을 재서 자리를 잡는다(알약 안쪽 여백 7dp씩).
                val measurer = androidx.compose.ui.text.rememberTextMeasurer()
                val dens = androidx.compose.ui.platform.LocalDensity.current
                val pillStyle = androidx.compose.ui.text.TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, fontFamily = if (hand) skin.handFamily else null)
                fun pillBox(id: String, text: String) {
                    val px = measurer.measure(text, pillStyle, maxLines = 1).size.width + with(dens) { 14.dp.toPx() }
                    val w = with(dens) { px.toSp() }
                    inline[id] = androidx.compose.foundation.text.InlineTextContent(
                        androidx.compose.ui.text.Placeholder(w, 18.sp, androidx.compose.ui.text.PlaceholderVerticalAlign.TextCenter),
                    ) {
                        Box(
                            Modifier.fillMaxSize().clip(RoundedCornerShape(999.dp)).background(Glass.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) { Text(text, style = pillStyle, color = GraphColors.label, maxLines = 1, softWrap = false) }
                    }
                }
                val line = androidx.compose.ui.text.buildAnnotatedString {
                    e.fields.forEachIndexed { i, (k, v) ->
                        if (i > 0) append("   ")
                        val f = byKey[k.trim()]
                        val kind = f?.let { com.arch.sns.core.domain.graph.GraphWire.kindOf(it) }
                        val url = (f?.get("value") as? String)?.trim()?.takeIf { it.isNotEmpty() }
                        withStyle(androidx.compose.ui.text.SpanStyle(color = GraphColors.muted)) { append(k) }
                        append(" ")
                        if (kind == "url" && url != null) {
                            appendInlineContent("u$i", "URL")
                            box("u$i", 16) { UrlHostIcon(url, { askUrl = it }, size = 16, tint = GraphColors.label) }
                        } else if (kind == "items" && listItemsOf(f).isNotEmpty()) {
                            // 리스트: 항목 알약 두 개까지 + `+N`.
                            val items = listItemsOf(f)
                            items.take(2).forEachIndexed { j, t ->
                                if (j > 0) append(" ")
                                appendInlineContent("l$i-$j", t)
                                pillBox("l$i-$j", t)
                            }
                            if (items.size > 2) withStyle(androidx.compose.ui.text.SpanStyle(color = GraphColors.muted)) { append(" +${items.size - 2}") }
                        } else if (kind == "check") {
                            appendInlineContent("c$i", if (v == "✓") "체크됨" else "체크 안 됨")
                            box("c$i", 14) {
                                CheckBoxMark(v == "✓", fill = GraphColors.label, line = GraphColors.muted, mark = GraphColors.canvas, size = 13.dp)
                            }
                        } else {
                            withStyle(
                                androidx.compose.ui.text.SpanStyle(
                                    color = GraphColors.label,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = if (hand) skin.handFamily else null,
                                ),
                            ) { append(v) }
                        }
                    }
                }
                Text(line, inlineContent = inline, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                UrlOpenDialog(askUrl) { askUrl = null }
            }
            // 건 링크만(2026-11-17): 받은 링크 없음. 고리 기호는 제목 옆에만.
            if (e.links.isNotEmpty()) {
                LinkChipRow(e.links.map { it.first to it.second }, onLink = onLink)
            }
        }
        // 들어가기: 줄=잎 상세. `›`는 하위 있을 때만([Item.enter] 안). 잎만이면 자리만.
        if (onEnter != null) {
            val into = e.enter.latest
            Box(
                Modifier.size(width = 36.dp, height = 40.dp).clip(RoundedCornerShape(12.dp)).clickable { onEnter(e.enter) }
                    .semantics { contentDescription = "${into.title} 안으로" },
                contentAlignment = Alignment.Center,
            ) { Text("›", color = GraphColors.muted, fontSize = 22.sp) }
        } else {
            // 하위 기록이 없으면 `›` 없이 자리만(줄마다 오른쪽 끝을 맞춤).
            Spacer(Modifier.width(36.dp))
        }
    }
}

private val DoneGreen = StatusColors.done

private fun statusName(s: PlanStatus) = when (s) {
    PlanStatus.Planned -> "예정"
    PlanStatus.Held -> "보류"
    PlanStatus.Done -> "완료"
}

internal fun statusColor(s: PlanStatus) = when (s) {
    PlanStatus.Planned -> Planned
    PlanStatus.Held -> Held
    PlanStatus.Done -> DoneGreen
}

/** 타임라인 상태 pill(2026-11-23): 예정(호박)·완료(초록)·보류(장미) — 옅은 채움+테두리로 구분. 내 기록이면 눌러 고르기. */
@Composable
internal fun StatusPill(s: PlanStatus, onStatus: ((PlanStatus) -> Unit)?) {
    var open by remember { mutableStateOf(false) }
    val c = statusColor(s)
    val src = remember { MutableInteractionSource() }
    Box {
        Text(
            statusName(s) + if (onStatus != null) " ▾" else "",
            color = c,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.pressScale(src).clip(RoundedCornerShape(999.dp))
                .background(StatusColors.soft(c))
                .border(1.5.dp, c.copy(alpha = 0.9f), RoundedCornerShape(999.dp))
                .then(if (onStatus != null) Modifier.pressClick(src) { open = true } else Modifier)
                .padding(horizontal = 8.dp, vertical = 3.dp)
                .semantics { contentDescription = "상태 ${statusName(s)}" + if (onStatus != null) ", 바꾸기" else "" },
        )
        if (onStatus != null) {
            androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = Paper.white) {
                listOf(PlanStatus.Planned, PlanStatus.Done, PlanStatus.Held).forEach { k ->
                    androidx.compose.material3.DropdownMenuItem(
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(statusColor(k)))
                                Spacer(Modifier.width(8.dp))
                                Text(statusName(k), color = Paper.ink, fontSize = 13.sp, fontWeight = if (k == s) FontWeight.Bold else FontWeight.Normal)
                                if (k == s) Text("  ✓", color = Paper.accentInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        },
                        onClick = { open = false; if (k != s) onStatus(k) },
                    )
                }
            }
        }
    }
}

/** 타임라인 링크 칩 한 줄: 고리 기호 + 타이틀(이름 라벨·받은 링크 없음, 2026-11-17). 두 개까지, 나머지 `+N`. */
@Composable
private fun LinkChipRow(items: List<Pair<String, String?>>, onLink: (String) -> Unit) {
    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        items.take(2).forEach { (title, id) ->
            val tint = if (id == null) GraphColors.muted else Paper.accent
            Row(
                Modifier.widthIn(max = 150.dp).clip(RoundedCornerShape(999.dp))
                    .border(1.dp, tint.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                    .then(if (id != null) Modifier.clickable { onLink(id) } else Modifier)
                    .padding(start = 7.dp, end = 9.dp, top = 3.dp, bottom = 3.dp)
                    .semantics { contentDescription = "링크 $title" + if (id != null) ", 기록으로" else "" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.Icon(GraphIcons.Link, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text(title, color = tint, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (items.size > 2) Text("+${items.size - 2}", color = GraphColors.muted, fontSize = 11.5.sp)
    }
}

/** 빈 타임라인 자리(2026-11-17): 흐린 점선과 빈 점, `아직 기록이 없어요`와 더하는 방법. */
@Composable
internal fun EmptyLine() {
    val line = GraphColors.label.copy(alpha = 0.22f)
    Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
        Spacer(Modifier.width(TimelineTimeW))
        Box(
            Modifier.width(TimelineRailW).fillMaxHeight().drawBehind {
                val x = size.width / 2
                drawLine(line, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.5.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
            },
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(Modifier.padding(top = 5.dp).size(12.dp).clip(CircleShape).background(GraphColors.canvas).border(1.5.dp, line, CircleShape))
        }
        Column(Modifier.weight(1f).padding(start = 6.dp, top = 2.dp, bottom = 28.dp)) {
            Text("아직 기록이 없어요", color = GraphColors.label.copy(alpha = 0.8f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text("날짜 옆 +를 누르거나 위아래로 당겨 추가해요", color = GraphColors.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/**
 * 타임라인·장소 보기 머리(2026-11-19): 지금 어떤 기록을 보는지. 기록 안이면 [block]의 분류 색 점과 `@분류`,
 * 세리프 타이틀, 그 아래 흐린 [sub](`하위 기록 8개`, `장소 6곳`). 처음 화면은 머리 없음(2026-11-23).
 */
internal data class ViewHead(val block: com.arch.sns.core.domain.graph.GraphBlock?, val title: String, val sub: String)

@Composable
internal fun ViewHeadRow(h: ViewHead, modifier: Modifier = Modifier, compact: Boolean = false) {
    val kc = h.block?.let { GraphColors.keyword(it.keyword) }
    if (compact) {
        // 한 줄 머리(2026-11-24, 타임라인): 분류 색 짧은 막대, `@분류`, 타이틀. 개수 줄 없음.
        Row(modifier.padding(start = 4.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(3.dp).height(18.dp).clip(RoundedCornerShape(2.dp)).background(kc ?: GraphColors.label.copy(alpha = 0.5f)))
            Spacer(Modifier.width(8.dp))
            if (h.block != null) {
                Text(
                    "@${h.block.keyword}", color = com.arch.sns.core.designsystem.ArchPaper.onKeyword, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(kc!!).padding(horizontal = 7.dp, vertical = 1.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                h.title, color = GraphColors.label, fontSize = 15.sp, fontFamily = com.arch.sns.core.designsystem.SerifFamily, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
        return
    }
    Row(modifier.padding(start = 4.dp, end = 4.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        // 분류 색 막대: 기록 안이면 그 분류 색, 처음 화면은 별빛.
        Box(Modifier.width(3.dp).height(34.dp).clip(RoundedCornerShape(2.dp)).background(kc ?: GraphColors.label.copy(alpha = 0.5f)))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (h.block != null) {
                    Text(
                        "@${h.block.keyword}", color = com.arch.sns.core.designsystem.ArchPaper.onKeyword, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(kc!!).padding(horizontal = 7.dp, vertical = 1.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    h.title, color = GraphColors.label, fontSize = 17.sp, fontFamily = com.arch.sns.core.designsystem.SerifFamily, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
            Text(h.sub, color = GraphColors.muted, fontSize = 11.5.sp, maxLines = 1)
        }
    }
}

/**
 * 다음 일정 버튼(2026-11-30): 유리 카드 알약(높이 48). 왼쪽 하늘색 동그라미에 시계, 가운데 두 줄
 * `다음 일정`(작게)과 `18:30 한강 하프`(오늘이 아니면 `내일 08:00`, `12월 3일 08:00`), 오른쪽 방향 ↑/↓.
 */
@Composable
internal fun NextScheduleButton(e: RecordTimeline.Item, now: Long, up: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val zone = remember { java.time.ZoneId.systemDefault() }
    val b = e.group.latest
    val whenText = remember(b.createdAt, now / 60_000) {
        val t = java.time.Instant.ofEpochMilli(b.createdAt).atZone(zone)
        val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val hm = "%02d:%02d".format(t.hour, t.minute)
        when (t.toLocalDate()) {
            today -> hm
            today.plusDays(1) -> "내일 $hm"
            else -> "${t.monthValue}월 ${t.dayOfMonth}일 $hm"
        }
    }
    val src = remember { MutableInteractionSource() }
    Row(
        modifier.pressScale(src).height(48.dp).widthIn(max = 260.dp)
            .shadow(10.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp))
            .background(PathPaint.current.panel)
            .border(1.dp, com.arch.sns.core.designsystem.ArchColors.accentGlow.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .pressClick(src, onClick = onClick)
            .padding(start = 8.dp, end = 12.dp)
            .semantics { contentDescription = "다음 일정 $whenText ${b.title}로 이동" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(Paper.accent), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(GraphIcons.Time, contentDescription = null, tint = Paper.accentInk, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f, fill = false)) {
            Text("다음 일정", color = GraphColors.muted, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(whenText, color = PathPaint.current.accentText, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Spacer(Modifier.width(6.dp))
                Text(b.title, color = GraphColors.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(if (up) "↑" else "↓", color = GraphColors.muted, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

/** 다음 일정 표시(2026-11-30): 타이틀 옆 하늘색 테두리 작은 알약 `다음`. */
@Composable
internal fun NextTag() {
    Text(
        "다음 일정",
        color = PathPaint.current.accentText,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(999.dp))
            .border(1.dp, PathPaint.current.accentText.copy(alpha = 0.8f), RoundedCornerShape(999.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

/** 날짜 옆 + 메뉴를 연 날(2026-11-30). 한 번에 하나. */
private var addMenuFor by androidx.compose.runtime.mutableStateOf<java.time.LocalDate?>(null)

/** 날짜 옆 + 메뉴: `새 기록`, `붙여넣기`(복사한 기록을 그날 맨 끝 시각으로). */
@Composable
private fun AddMenu(day: java.time.LocalDate, onAdd: (() -> Unit)?, onPaste: (() -> Unit)?) {
    if (onAdd == null || onPaste == null) return
    androidx.compose.material3.DropdownMenu(expanded = addMenuFor == day, onDismissRequest = { addMenuFor = null }, containerColor = Paper.white) {
        androidx.compose.material3.DropdownMenuItem(
            text = { Text("새 기록", color = Paper.ink, fontSize = 13.sp) },
            leadingIcon = { androidx.compose.material3.Icon(GraphIcons.Plus, contentDescription = null, tint = Paper.sub, modifier = Modifier.size(16.dp)) },
            onClick = { addMenuFor = null; onAdd() },
        )
        androidx.compose.material3.DropdownMenuItem(
            text = { Text("붙여넣기", color = Paper.ink, fontSize = 13.sp) },
            leadingIcon = { androidx.compose.material3.Icon(GraphIcons.Paste, contentDescription = null, tint = Paper.sub, modifier = Modifier.size(16.dp)) },
            onClick = { addMenuFor = null; onPaste() },
        )
    }
}

/** 맨 위 날짜 옆 뒤집기(2026-11-30). [newestFirst]면 지금 최신이 위. */
internal class Flip(val newestFirst: Boolean, val onFlip: () -> Unit)

/**
 * 뒤집기 알약: `최근순 ⇅`(오래된순이면 `오래된순 ⇅`), 하늘색 테두리 높이 26. 맨 위 날짜 머리 오른쪽 끝.
 * 누르면 순서가 뒤집혀 맨 위 날짜가 반대쪽 끝 날짜로 바뀐다.
 */
@Composable
internal fun FlipChip(f: Flip) {
    val src = remember { MutableInteractionSource() }
    val c = PathPaint.current.accentText
    Row(
        Modifier.pressScale(src).height(26.dp).clip(RoundedCornerShape(999.dp))
            .border(1.dp, c.copy(alpha = 0.7f), RoundedCornerShape(999.dp))
            .pressClick(src, onClick = f.onFlip)
            .padding(horizontal = 9.dp)
            .semantics { contentDescription = (if (f.newestFirst) "최근순" else "오래된순") + ", 누르면 뒤집기" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (f.newestFirst) "최근순" else "오래된순", color = c, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Spacer(Modifier.width(4.dp))
        Text("⇅", color = c, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

