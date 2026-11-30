package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.designsystem.ArchPaper
import com.arch.sns.core.designsystem.ArchSkinTokens
import com.arch.sns.core.designsystem.CoverSlot
import com.arch.sns.core.designsystem.DayMarkSlot
import com.arch.sns.core.designsystem.FieldValueSlot
import com.arch.sns.core.designsystem.PeriodMarkSlot
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.PlanStatus
import com.arch.sns.core.domain.graph.RecordCalendar
import com.arch.sns.core.domain.graph.RecordPath
import com.arch.sns.core.domain.graph.RecordTimeline
import java.time.LocalDate

/**
 * 다이어리 스킨: 날을 고르면 목록 대신 **그날 한 쪽**(2026-11-23).
 * 줄 공책 · 큰 날짜 · 기간 테이프 · 폴라로이드 · 시각+도장 · `@분류` · 명조 타이틀 · 손글씨 항목.
 */

/** 줄 공책 가로선. */
internal fun Modifier.linedNotebook(line: Color): Modifier = drawBehind {
    val step = 28.dp.toPx()
    var y = step
    while (y < size.height) {
        drawLine(line, Offset(12.dp.toPx(), y), Offset(size.width - 8.dp.toPx(), y), strokeWidth = 1.dp.toPx())
        y += step
    }
    // 왼쪽 여백 세로선
    drawLine(line.copy(alpha = 0.55f), Offset(10.dp.toPx(), 0f), Offset(10.dp.toPx(), size.height), 1.2.dp.toPx())
}

@Composable
internal fun DiaryDayPage(
    day: LocalDate,
    today: LocalDate,
    list: List<RecordCalendar.Entry>,
    skin: ArchSkinTokens,
    onAdd: () -> Unit,
    /** 타임라인으로(기록 있을 때). 없으면 `더보기` 숨김(2026-11-24). */
    onMore: (() -> Unit)? = null,
    onItem: (RecordPath.Group) -> Unit,
    onEnter: ((RecordPath.Group) -> Unit)?,
    hasChildren: (RecordPath.Group) -> Boolean,
    onSetStatus: (String, PlanStatus) -> Unit,
    canEdit: (GraphBlock) -> Boolean,
    wide: Boolean,
    modifier: Modifier = Modifier,
) {
    val rel = when (day) {
        today -> "오늘"
        today.plusDays(1) -> "내일"
        today.minusDays(1) -> "어제"
        else -> null
    }
    val periods = remember(list, day) {
        list.filter { it.period }.mapNotNull { e -> RecordCalendar.periodDayLabel(e, day)?.let { e to it } }
    }
    val covers = remember(list) {
        list.mapNotNull { it.block.cover }.distinct().take(2)
    }
    val singles = remember(list) { list.filter { !it.period } }
    val paper = Color(0xFFF7F3EA).copy(alpha = if (wide) 0.92f else 0.88f)
    val line = Color(0xFF2A3A4A).copy(alpha = 0.10f)

    Column(
        modifier
            .clip(RoundedCornerShape(4.dp))
            .background(paper)
            .linedNotebook(line)
            .border(1.dp, Glass.copy(alpha = 0.18f), RoundedCornerShape(4.dp))
            .padding(start = 14.dp, end = 12.dp, top = 14.dp, bottom = 8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                RecordCalendar.pageTitle(day),
                color = GraphColors.label,
                fontSize = if (wide) 28.sp else 24.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = skin.titleFamily,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (rel != null) {
                Spacer(Modifier.width(8.dp))
                Text(
                    rel,
                    color = Paper.accentInk,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = skin.handFamily,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Paper.accent)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            if (onMore != null) {
                Text(
                    "더보기",
                    color = Paper.accentInk,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = skin.handFamily,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onMore)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .semantics { contentDescription = "타임라인에서 더 보기" },
                )
                Spacer(Modifier.width(2.dp))
            }
            Box(
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .then(
                        if (rel == "오늘") Modifier.background(Paper.accent)
                        else Modifier.border(1.dp, Glass.copy(alpha = 0.4f), CircleShape),
                    )
                    .clickable(onClick = onAdd)
                    .semantics { contentDescription = "이 날로 새 기록" },
                contentAlignment = Alignment.Center,
            ) {
                Text("+", color = if (rel == "오늘") Paper.accentInk else GraphColors.label, fontSize = 16.sp)
            }
        }

        if (periods.isNotEmpty() && skin.periodMark == PeriodMarkSlot.Tape) {
            Spacer(Modifier.height(10.dp))
            periods.forEach { (e, label) ->
                CalendarPeriodMark(
                    entry = e.copy(block = e.block.copy(title = label)),
                    skin = skin,
                    wide = wide,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .padding(bottom = 4.dp)
                        .clickable { onItem(e.group) },
                )
            }
        }

        if (covers.isNotEmpty() && skin.cover == CoverSlot.Polaroid) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                covers.forEachIndexed { i, cover ->
                    CalendarCoverThumb(
                        cover = cover,
                        skin = skin,
                        modifier = Modifier
                            .graphicsLayer { rotationZ = if (i == 0) -3f else 5f }
                            .size(width = 56.dp, height = 64.dp),
                    )
                }
            }
        }

        if (list.isEmpty()) {
            Text(
                "이 날은 기록이 없어요",
                color = GraphColors.muted,
                fontSize = 14.sp,
                fontFamily = skin.handFamily,
                modifier = Modifier.padding(vertical = 20.dp),
            )
        }

        // 하루 기록만 줄로(기간은 위 테이프). 하루 기록이 없고 기간만 있으면 테이프만.
        LazyColumn(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            items(singles, key = { it.block.id }) { e ->
                DiaryDayRow(e, skin, onItem, onEnter, hasChildren, onSetStatus, canEdit)
            }
        }
    }
}

@Composable
private fun DiaryDayRow(
    e: RecordCalendar.Entry,
    skin: ArchSkinTokens,
    onItem: (RecordPath.Group) -> Unit,
    onEnter: ((RecordPath.Group) -> Unit)?,
    hasChildren: (RecordPath.Group) -> Boolean,
    onSetStatus: (String, PlanStatus) -> Unit,
    canEdit: (GraphBlock) -> Boolean,
) {
    val kc = GraphColors.keyword(e.block.keyword)
    val fields = remember(e.block.id, e.block.wire) {
        RecordTimeline.details(e.block).first
    }
    val done = e.status == PlanStatus.Done
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable { onItem(e.group) }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            if (e.period) "기간" else e.time,
            color = GraphColors.label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = skin.titleFamily,
            modifier = Modifier.width(40.dp),
        )
        if (skin.dayMark == DayMarkSlot.Stamp) {
            Box(
                Modifier
                    .padding(top = 1.dp)
                    .size(18.dp)
                    .graphicsLayer { rotationZ = stampTilt(e.block.id) }
                    .clip(CircleShape)
                    .then(
                        if (done) Modifier.background(kc.copy(alpha = 0.92f))
                        else Modifier.background(kc.copy(alpha = 0.12f)).border(1.5.dp, kc, CircleShape),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stampLabel(e.block.title),
                    color = if (done) ArchPaper.onKeyword else kc,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = skin.handFamily,
                    textDecoration = if (e.status == PlanStatus.Held) TextDecoration.LineThrough else TextDecoration.None,
                )
            }
        } else {
            Box(
                Modifier.padding(top = 5.dp).size(10.dp).clip(CircleShape)
                    .then(if (done) Modifier.background(kc) else Modifier.border(2.dp, kc, CircleShape)),
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "@${e.block.keyword}",
                    color = ArchPaper.onKeyword,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(kc)
                        .padding(horizontal = 7.dp, vertical = 1.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    e.block.title,
                    color = GraphColors.label.copy(alpha = if (e.status == PlanStatus.Held) 0.55f else 1f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = skin.titleFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = if (e.status == PlanStatus.Held) TextDecoration.LineThrough else TextDecoration.None,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                StatusPill(e.status, if (canEdit(e.block)) ({ st -> onSetStatus(e.block.id, st) }) else null)
            }
            if (fields.isNotEmpty()) {
                val hand = skin.fieldValue == FieldValueSlot.Hand || skin.handValues
                Text(
                    fields.joinToString("   ") { (k, v) -> "$k $v" },
                    color = GraphColors.label.copy(alpha = 0.75f),
                    fontSize = 13.sp,
                    fontFamily = if (hand) skin.handFamily else null,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        if (onEnter != null && hasChildren(e.group)) {
            Box(
                Modifier
                    .size(width = 36.dp, height = 36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onEnter(e.group) }
                    .semantics { contentDescription = "${e.block.title} 안으로" },
                contentAlignment = Alignment.Center,
            ) { Text("›", color = GraphColors.muted, fontSize = 22.sp) }
        }
    }
}
