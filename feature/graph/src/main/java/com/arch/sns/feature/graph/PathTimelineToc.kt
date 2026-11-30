package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.designsystem.LocalArchSkin
import com.arch.sns.core.designsystem.TimelineSlot
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.PlanStatus
import com.arch.sns.core.domain.graph.RecordPath
import com.arch.sns.core.domain.graph.RecordTimeline

/*
 * 다이어리 타임라인 A **목차 쪽**(2026-11-30, 시안 D4). 동작(끌어 언제 옮기기, 날짜 옆 +, 당겨 추가, 정렬)은
 * 기본 타임라인과 같고 겉만 바꾼다. [PathTimelineList]의 줄·날짜 머리가 [TimelineSlot.Toc]이면 여기로 온다.
 */

/** 지금 스킨이 목차 쪽 타임라인인가. */
@Composable
internal fun tocTimeline(): Boolean = LocalArchSkin.current.timeline == TimelineSlot.Toc

private val NoW = 46.dp
/** 손글씨 잉크: 밤하늘 위라 밝은 하늘빛(시안의 파란 펜 자리). */
internal val Hand get() = PathPaint.current.hand

/**
 * 목차 쪽 표제: 분류 테이프, 명조 타이틀, 기간과 기록 수, 손글씨 요약, 오른쪽 대표 사진 폴라로이드.
 * 아래 `목 차` 머리글과 굵은 선. 기록 안에 들어왔을 때만([within]).
 */
@Composable
internal fun TocCover(within: GraphBlock, lines: List<RecordTimeline.Line>, modifier: Modifier = Modifier) {
    val skin = LocalArchSkin.current
    val zone = remember { java.time.ZoneId.systemDefault() }
    val items = lines.filterIsInstance<RecordTimeline.Item>()
    val range = remember(items) {
        val days = items.map { java.time.Instant.ofEpochMilli(it.group.latest.createdAt).atZone(zone).toLocalDate() }
        val a = days.minOrNull()
        val b = days.maxOrNull()
        fun f(d: java.time.LocalDate) = "%d.%02d".format(d.monthValue, d.dayOfMonth)
        when {
            a == null || b == null -> null
            a == b -> f(a)
            else -> "${f(a)} ~ ${f(b)}"
        }
    }
    val kc = GraphColors.keyword(within.keyword)
    Column(modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "@${within.keyword}",
                    color = GraphColors.label,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = skin.handFamily,
                    modifier = Modifier
                        .graphicsLayer { rotationZ = -2f }
                        .background(kc.copy(alpha = 0.55f))
                        .padding(horizontal = 10.dp, vertical = 1.dp),
                )
                Text(
                    within.title,
                    color = GraphColors.label,
                    fontSize = 26.sp,
                    lineHeight = 32.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = skin.titleFamily,
                )
                val meta = listOfNotNull(range, "기록 ${items.size}개").joinToString("   ")
                Text(meta, color = GraphColors.muted, fontSize = 11.5.sp)
                within.subtitle?.takeIf { it.isNotBlank() }?.let {
                    Text(it, color = Hand, fontSize = 17.sp, lineHeight = 23.sp, fontFamily = skin.handFamily)
                }
            }
            within.cover?.let { cover ->
                CalendarCoverThumb(
                    cover = cover,
                    skin = skin,
                    modifier = Modifier.padding(top = 6.dp).size(width = 96.dp, height = 112.dp).graphicsLayer { rotationZ = 5f },
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 18.dp).drawBehind {
                drawLine(GraphColors.label, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.5.dp.toPx())
            }.padding(bottom = 6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text("목 차", color = GraphColors.label, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = skin.titleFamily, letterSpacing = 4.sp)
        }
    }
}

/** 목차 쪽 날짜 머리: 명조 날짜, `오늘`·`내일`·`어제` 손글씨, + 기록 추가, 오른쪽 점선. */
@Composable
internal fun TocDayHead(d: RecordTimeline.Day, first: Boolean, modifier: Modifier = Modifier, onAdd: (() -> Unit)? = null, flip: Flip? = null) {
    val skin = LocalArchSkin.current
    Row(
        modifier.fillMaxWidth().padding(top = if (first) 10.dp else 22.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(d.label, color = GraphColors.label, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = skin.titleFamily, maxLines = 1)
        if (d.rel != null) {
            Spacer(Modifier.width(8.dp))
            Text(d.rel!!, color = StatusColors.heldInk, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = skin.handFamily)
        }
        if (onAdd != null) {
            Spacer(Modifier.width(6.dp))
            val src = remember { MutableInteractionSource() }
            Box(
                Modifier.pressScale(src).size(26.dp).clip(CircleShape)
                    .border(1.dp, GraphColors.label.copy(alpha = 0.35f), CircleShape)
                    .pressClick(src, onClick = onAdd)
                    .semantics { contentDescription = "${d.label}에 기록 추가" },
                contentAlignment = Alignment.Center,
            ) { androidx.compose.material3.Icon(GraphIcons.Plus, contentDescription = null, tint = GraphColors.label, modifier = Modifier.size(15.dp)) }
        }
        Spacer(Modifier.width(12.dp))
        DottedRule(Modifier.weight(1f))
        if (flip != null) { Spacer(Modifier.width(8.dp)); FlipChip(flip) }
    }
}

/**
 * 목차 한 줄: `No.004  타이틀 ······ 06:40`, 아래 손글씨 한 줄(요약, 없으면 항목), 완료면 작은 `완` 도장.
 * 예정은 연필 밑줄(흐림), 보류는 줄 긋기. 하위가 있으면 오른쪽 `›`. 줄 아래 점선.
 */
@Composable
internal fun TocLine(
    e: RecordTimeline.Item,
    onItem: (RecordPath.Group) -> Unit,
    onTime: (String) -> Unit,
    modifier: Modifier = Modifier,
    timeText: String? = null,
    onStatus: ((PlanStatus) -> Unit)? = null,
    onEnter: ((RecordPath.Group) -> Unit)? = null,
    next: Boolean = false,
) {
    val skin = LocalArchSkin.current
    val b = e.group.latest
    val c = GraphColors.keyword(b.keyword)
    val faint = e.status != PlanStatus.Done
    val rule = GraphColors.label.copy(alpha = 0.22f)
    Row(
        modifier.fillMaxWidth().drawBehind {
            drawLine(
                rule, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f),
                strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
            )
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier.weight(1f).clickable { onItem(e.group) }
                .padding(top = 12.dp, bottom = 10.dp)
                .semantics { contentDescription = "${b.title} 자세히" },
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    b.archiveNo?.let { "%03d".format(it) }.orEmpty(),
                    color = GraphColors.muted,
                    fontSize = 11.5.sp,
                    fontFamily = skin.titleFamily,
                    modifier = Modifier.width(NoW).padding(start = 4.dp),
                )
                Text(
                    b.title,
                    color = GraphColors.label.copy(alpha = if (faint) 0.6f else 1f),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = skin.titleFamily,
                    textDecoration = if (e.status == PlanStatus.Held) TextDecoration.LineThrough else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 220.dp),
                )
                DottedRule(Modifier.weight(1f).padding(start = 8.dp, end = 8.dp, bottom = 5.dp))
                Text(
                    timeText ?: e.time,
                    color = if (timeText != null) Paper.accent else GraphColors.label,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = skin.titleFamily,
                    maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { onTime(b.id) }
                        .padding(horizontal = 2.dp, vertical = 2.dp)
                        .semantics { contentDescription = "${e.time}, 언제 바꾸기" },
                )
            }
            if (e.until != null) {
                Text(e.until!!, color = GraphColors.muted, fontSize = 12.sp, fontFamily = skin.titleFamily, modifier = Modifier.padding(start = NoW, top = 2.dp))
            }
            val hand = e.summary ?: e.fields.takeIf { it.isNotEmpty() }?.joinToString("   ") { (k, v) -> "$k $v" }
            Row(
                Modifier.padding(start = NoW, top = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (hand != null) {
                    Text(
                        hand,
                        color = Hand.copy(alpha = if (faint) 0.7f else 1f),
                        fontSize = 16.sp,
                        fontFamily = skin.handFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                when (e.status) {
                    PlanStatus.Done -> Box(
                        Modifier.size(18.dp).graphicsLayer { rotationZ = stampTilt(b.id); alpha = 0.85f }
                            .border(1.6.dp, c, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Text("완", color = c, fontSize = 9.sp, fontWeight = FontWeight.Bold, fontFamily = skin.titleFamily) }
                    else -> StatusPill(e.status, onStatus)
                }
                if (next) NextTag()
            }
        }
        if (onEnter != null) {
            Box(
                Modifier.size(width = 36.dp, height = 40.dp).clip(RoundedCornerShape(12.dp)).clickable { onEnter(e.enter) }
                    .semantics { contentDescription = "${e.enter.latest.title} 안으로" },
                contentAlignment = Alignment.Center,
            ) { Text("›", color = GraphColors.muted, fontSize = 22.sp) }
        }
    }
}

/** 목차 점선(타이틀과 시각 사이, 날짜 머리 오른쪽). */
@Composable
private fun DottedRule(modifier: Modifier) {
    val c = GraphColors.label.copy(alpha = 0.35f)
    Box(
        modifier.height(2.dp).drawBehind {
            drawLine(
                c, Offset(0f, size.height / 2), Offset(size.width, size.height / 2),
                strokeWidth = 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, 5.dp.toPx())),
            )
        },
    )
}
