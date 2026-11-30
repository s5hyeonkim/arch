package com.arch.sns.feature.graph

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.designsystem.LocalArchSkin
import com.arch.sns.core.designsystem.OrbitSlot
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.PlanStatus
import com.arch.sns.core.domain.graph.RecordPath
import com.arch.sns.core.domain.graph.RecordTimeline

/** 지금 스킨이 기록 안을 **한 쪽**으로 그리는가(다이어리, 2026-11-30). */
@Composable
internal fun diaryPage(): Boolean = LocalArchSkin.current.orbit == OrbitSlot.Page

private val LineGap = 32.dp
private val MarginX = 18.dp

/**
 * 다이어리 **하위 리스트**(2026-11-30, 시안 D2 `그날 한 쪽`). 기본 스킨에서 기록 안의 가운데 기록 + 궤도 자리.
 * 줄 공책 한 쪽: 위에 큰 날짜 숫자와 요일·시각, `하위 N개`, 오른쪽 분류 테이프(타이틀), 손글씨 요약, 사진 폴라로이드 두 장.
 * 아래 하위 기록마다 시각과 도장, `@분류`, 명조 타이틀, 손글씨 항목 한 줄, 요약. 맨 아래 `+ 하위 기록`.
 * 줄 누르기 = 그 기록 안으로(궤도와 같음), 꾹 = 상세. 머리 누르기 = 이 기록 상세.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PathDiaryPage(
    graph: ConnectionGraph,
    inst: GraphBlock,
    items: List<RecordPath.Group>,
    actions: PathActions,
    onAdd: () -> Unit,
    canAdd: Boolean,
    top: Dp,
    /** 본문 시트의 `편집`(2026-11-30). */
    canEdit: Boolean = false,
    /** 같은 기록 바로 추가(번개 배지, 2026-11-30). */
    onBolt: (() -> Unit)? = null,
    bottom: Dp,
    side: Dp,
    modifier: Modifier = Modifier,
) {
    val skin = LocalArchSkin.current
    val zone = remember { java.time.ZoneId.systemDefault() }
    val at = remember(inst.createdAt) { java.time.Instant.ofEpochMilli(inst.createdAt).atZone(zone) }
    val week = listOf("월요일", "화요일", "수요일", "목요일", "금요일", "토요일", "일요일")
    val kc = GraphColors.keyword(inst.keyword)
    val ruled = PathPaint.current.rule
    val margin = PathPaint.current.margin
    var viewer by remember(inst.id) { mutableStateOf(false) }
    // 본문 배지(2026-11-30): 궤도의 구슬 배지와 같은 것을 타이틀 테이프 옆에.
    val body = inst.body?.takeIf { it.isNotBlank() }
    var bodyOpen by remember(inst.id) { mutableStateOf(false) }
    if (bodyOpen && body != null) BodySheet(inst.title, body, if (canEdit) ({ actions.open(inst.id); actions.startEdit() }) else null) { bodyOpen = false }
    Box(
        modifier.fillMaxSize().drawBehind {
            // 줄 공책: 가로줄과 왼쪽 여백선.
            val gap = LineGap.toPx()
            var y = top.toPx() + gap
            while (y < size.height) {
                drawLine(ruled, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                y += gap
            }
            val x = side.toPx() + MarginX.toPx()
            drawLine(margin, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
        },
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(start = side + MarginX + 10.dp, end = side + 6.dp, top = top, bottom = bottom),
        ) {
            // 머리: 큰 날짜 숫자, 요일·시각, 하위 수, 오른쪽 타이틀 테이프.
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { actions.openSheet(inst.id, true) }
                    .semantics { contentDescription = "${inst.title} 자세히" },
                verticalAlignment = Alignment.Bottom,
            ) {
                Text("${at.dayOfMonth}", color = GraphColors.label, fontSize = 56.sp, lineHeight = 56.sp, fontWeight = FontWeight.Bold, fontFamily = skin.titleFamily)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "${at.monthValue}월 ${week[at.dayOfWeek.value - 1]}",
                        color = Hand, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = skin.titleFamily,
                    )
                    Text(if (items.isEmpty()) "하위 없음" else "하위 ${items.size}개", color = GraphColors.muted, fontSize = 11.5.sp)
                }
                Spacer(Modifier.weight(1f))
                Text(
                    inst.title,
                    color = com.arch.sns.core.designsystem.ArchPaper.onKeyword,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = skin.handFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 10.dp).widthIn(max = 180.dp)
                        .graphicsLayer { rotationZ = 3f }
                        .background(kc.copy(alpha = 0.85f))
                        .padding(horizontal = 12.dp, vertical = 3.dp),
                )
                if (body != null) BodyBadge(Modifier.padding(bottom = 2.dp)) { bodyOpen = true }
                if (onBolt != null) BoltBadge(Modifier.padding(bottom = 2.dp), onBolt)
            }
            inst.subtitle?.takeIf { it.isNotBlank() }?.let {
                Text(it, color = Hand, fontSize = 18.sp, lineHeight = LineGap.value.sp, fontFamily = skin.handFamily, modifier = Modifier.padding(top = 2.dp))
            }
            // 사진 폴라로이드(두 장까지). 누르면 크게 보기.
            val photos = inst.photos.take(2)
            if (photos.isNotEmpty()) {
                Box(
                    Modifier.padding(top = 12.dp, bottom = 6.dp).height(150.dp).fillMaxWidth()
                        .clickable { viewer = true }
                        .semantics { contentDescription = "${inst.title} 사진 크게 보기" },
                ) {
                    photos.forEachIndexed { i, p ->
                        CalendarCoverThumb(
                            cover = p,
                            skin = skin,
                            modifier = Modifier
                                .offset(x = (i * 140).dp, y = if (i == 0) 6.dp else 0.dp)
                                .size(width = 128.dp, height = 140.dp)
                                .graphicsLayer { rotationZ = if (i == 0) -4f else 5f },
                        )
                    }
                }
            }
            if (viewer) PhotoViewer(inst.photos, title = inst.title) { viewer = false }

            Spacer(Modifier.height(8.dp))
            items.forEach { g -> DiaryEntry(graph, inst, g, actions) }

            if (canAdd) {
                Box(
                    Modifier.padding(top = 12.dp).fillMaxWidth().height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .drawBehind {
                            drawRoundRect(
                                GraphColors.label.copy(alpha = 0.4f),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(
                                    width = 1.5.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())),
                                ),
                            )
                        }
                        .clickable(onClick = onAdd)
                        .semantics { contentDescription = "하위 기록 추가" },
                    contentAlignment = Alignment.Center,
                ) { Text("+ 하위 기록", color = Hand, fontSize = 18.sp, fontFamily = skin.handFamily, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** 하위 기록 한 칸: 시각과 도장 | `@분류` 타이틀, 손글씨 항목, 요약, 하위가 더 있으면 `하위 3개 ›`. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DiaryEntry(graph: ConnectionGraph, inst: GraphBlock, g: RecordPath.Group, actions: PathActions) {
    val skin = LocalArchSkin.current
    val b = g.latest
    val c = GraphColors.keyword(b.keyword)
    val status = PlanStatus.of(b)
    val zone = remember { java.time.ZoneId.systemDefault() }
    val time = remember(b.createdAt, inst.createdAt) {
        val t = java.time.Instant.ofEpochMilli(b.createdAt).atZone(zone)
        val d = java.time.Instant.ofEpochMilli(inst.createdAt).atZone(zone).toLocalDate()
        if (t.toLocalDate() == d) "%02d:%02d".format(t.hour, t.minute) else "%d.%02d".format(t.monthValue, t.dayOfMonth)
    }
    val fields = remember(b.wire) { RecordTimeline.details(b).first.take(3) }
    val kids = remember(graph, b.id) { RecordPath.children(graph, b).size }
    val held = status == PlanStatus.Held
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(10.dp))
            .combinedClickable(onClick = { actions.go(b.id) }, onLongClick = { actions.openSheet(b.id, true) })
            .graphicsLayer { alpha = if (held) 0.55f else 1f }
            .semantics { contentDescription = "${b.title}, 누르면 안으로, 꾹 누르면 자세히" },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.width(44.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(time, color = GraphColors.muted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            val ring = if (status == PlanStatus.Planned) {
                Modifier.drawBehind {
                    drawCircle(
                        c, radius = size.minDimension / 2 - 1.dp.toPx(),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                            width = 1.8.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())),
                        ),
                    )
                }
            } else Modifier.border(2.dp, c, CircleShape)
            Box(
                Modifier.size(30.dp).graphicsLayer { rotationZ = stampTilt(b.id); alpha = 0.9f }.then(ring),
                contentAlignment = Alignment.Center,
            ) { Text(stampLabel(b.title), color = c, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = skin.titleFamily, maxLines = 1) }
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "@${b.keyword}",
                    color = com.arch.sns.core.designsystem.ArchPaper.onKeyword,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(c).padding(horizontal = 8.dp, vertical = 1.dp),
                )
                Text(
                    b.title,
                    color = GraphColors.label,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = skin.titleFamily,
                    textDecoration = if (held) TextDecoration.LineThrough else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            if (fields.isNotEmpty()) {
                Text(
                    fields.joinToString("   ") { (k, v) -> "$k $v" },
                    color = Hand, fontSize = 18.sp, lineHeight = 26.sp, fontFamily = skin.handFamily,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            b.subtitle?.takeIf { it.isNotBlank() }?.let {
                Text(it, color = GraphColors.label, fontSize = 18.sp, lineHeight = 26.sp, fontFamily = skin.handFamily, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (kids > 0) {
                Text("하위 ${kids}개 ›", color = Hand, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = skin.handFamily, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}
