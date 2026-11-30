package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.designsystem.ArchColors
import com.arch.sns.core.designsystem.ArchPaper
import com.arch.sns.core.designsystem.ArchSkinTokens
import com.arch.sns.core.designsystem.CoverSlot
import com.arch.sns.core.designsystem.DayMarkSlot
import com.arch.sns.core.designsystem.PeriodMarkSlot
import com.arch.sns.core.domain.graph.PlanStatus
import com.arch.sns.core.domain.graph.RecordCalendar
import kotlin.math.absoluteValue

/**
 * 달력 칸에 입히는 스킨 슬롯(2026-11-23).
 * 점/도장 · 막대/테이프 · 둥근/폴라로이드. 동작은 같고 겉만 갈라진다.
 */

/** 도장 안 짧은 글자: 앞 숫자 우선, 없으면 타이틀 한두 글자. */
internal fun stampLabel(title: String): String {
    val t = title.trim()
    if (t.isEmpty()) return "·"
    val digits = t.takeWhile { it.isDigit() }
    if (digits.isNotEmpty()) return digits.take(2)
    return t.take(2)
}

/** 기록 id로 살짝 기울임(도장마다 조금씩 다르게). */
internal fun stampTilt(id: String): Float {
    val h = id.hashCode().absoluteValue % 17
    return (h - 8).toFloat()
}

@Composable
internal fun CalendarDayMark(
    entry: RecordCalendar.Entry,
    skin: ArchSkinTokens,
    wide: Boolean,
    modifier: Modifier = Modifier,
) {
    val kc = GraphColors.keyword(entry.block.keyword)
    val done = entry.status == PlanStatus.Done
    when (skin.dayMark) {
        DayMarkSlot.DotTitle -> {
            Row(modifier, verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(6.dp).clip(CircleShape)
                        .then(if (done) Modifier.background(kc) else Modifier.border(1.5.dp, kc, CircleShape)),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    entry.block.title,
                    color = GraphColors.label,
                    fontSize = if (wide) 12.sp else 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    textDecoration = if (entry.status == PlanStatus.Held) TextDecoration.LineThrough else TextDecoration.None,
                )
            }
        }
        DayMarkSlot.Stamp -> {
            val label = stampLabel(entry.block.title)
            val tilt = stampTilt(entry.block.id)
            Row(modifier, verticalAlignment = Alignment.CenterVertically) {
                val seal = skin.stampIsSeal
                Box(
                    Modifier
                        .size(if (wide) (if (seal) 15.dp else 14.dp) else (if (seal) 13.dp else 12.dp))
                        .graphicsLayer { rotationZ = tilt }
                        .clip(CircleShape)
                        .then(
                            when {
                                done && seal -> Modifier.background(kc.copy(alpha = 0.92f)).border(2.dp, kc.copy(alpha = 0.55f), CircleShape)
                                done -> Modifier.background(kc.copy(alpha = 0.92f))
                                seal -> Modifier.background(kc.copy(alpha = 0.12f)).border(2.dp, kc, CircleShape)
                                else -> Modifier.background(kc.copy(alpha = 0.12f)).border(1.5.dp, kc, CircleShape)
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        color = if (done) ArchPaper.onKeyword else kc,
                        fontSize = if (wide) 8.sp else 7.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = skin.handFamily,
                        maxLines = 1,
                        textDecoration = if (entry.status == PlanStatus.Held) TextDecoration.LineThrough else TextDecoration.None,
                    )
                }
                Spacer(Modifier.width(3.dp))
                Text(
                    entry.block.title,
                    color = GraphColors.label,
                    fontSize = if (wide) 11.sp else 9.5.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = if (entry.status == PlanStatus.Planned || skin.handValues) skin.handFamily else skin.titleFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    textDecoration = when (entry.status) {
                        PlanStatus.Held -> TextDecoration.LineThrough
                        PlanStatus.Planned -> TextDecoration.None
                        PlanStatus.Done -> TextDecoration.None
                    },
                    modifier = if (entry.status == PlanStatus.Planned) {
                        Modifier.drawBehind {
                            val y = size.height - 1.dp.toPx()
                            drawLine(
                                color = GraphColors.muted.copy(alpha = 0.55f),
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.5.dp.toPx())),
                            )
                        }
                    } else {
                        Modifier
                    },
                )
            }
        }
    }
}

@Composable
internal fun CalendarPeriodMark(
    entry: RecordCalendar.Entry,
    skin: ArchSkinTokens,
    wide: Boolean,
    modifier: Modifier = Modifier,
) {
    val kc = GraphColors.keyword(entry.block.keyword)
    val done = entry.status == PlanStatus.Done
    when (skin.periodMark) {
        PeriodMarkSlot.Bar -> {
            Row(
                modifier
                    .clip(RoundedCornerShape(5.dp))
                    .then(
                        if (done) Modifier.background(kc.copy(alpha = 0.9f))
                        else Modifier.border(1.5.dp, kc, RoundedCornerShape(5.dp)),
                    )
                    .padding(horizontal = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    entry.block.title,
                    color = if (done) ArchPaper.onKeyword else GraphColors.label,
                    fontSize = if (wide) 12.sp else 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                )
            }
        }
        PeriodMarkSlot.Tape -> {
            val tilt = stampTilt(entry.block.id) * 0.15f
            Row(
                modifier
                    .graphicsLayer { rotationZ = tilt }
                    .drawBehind {
                        val r = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                        drawRoundRect(
                            color = kc.copy(alpha = if (done) 0.78f else 0.22f),
                            cornerRadius = r,
                        )
                        // 마스킹 테이프 빗금
                        val step = 5.dp.toPx()
                        var x = -size.height
                        while (x < size.width + size.height) {
                            drawLine(
                                color = (if (done) Color.White else kc).copy(alpha = 0.18f),
                                start = Offset(x, 0f),
                                end = Offset(x + size.height, size.height),
                                strokeWidth = 1.2.dp.toPx(),
                            )
                            x += step
                        }
                        // 가장자리 살짝 찢긴 느낌(위·아래 미세 들쭉)
                        val edge = (if (done) Color.White else kc).copy(alpha = 0.35f)
                        drawLine(edge, Offset(1.dp.toPx(), 0.5.dp.toPx()), Offset(size.width - 1.dp.toPx(), 0.8.dp.toPx()), 1.dp.toPx())
                        drawLine(edge, Offset(1.5.dp.toPx(), size.height - 0.6.dp.toPx()), Offset(size.width - 2.dp.toPx(), size.height - 1.dp.toPx()), 1.dp.toPx())
                        if (!done) {
                            drawRoundRect(
                                color = kc.copy(alpha = 0.55f),
                                cornerRadius = r,
                                style = Stroke(width = 1.dp.toPx()),
                            )
                        }
                    }
                    .padding(horizontal = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    entry.block.title,
                    color = if (done) ArchPaper.onKeyword else GraphColors.label,
                    fontSize = if (wide) 11.sp else 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = skin.handFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    textDecoration = if (entry.status == PlanStatus.Held) TextDecoration.LineThrough else TextDecoration.None,
                )
            }
        }
    }
}

@Composable
internal fun CalendarCoverThumb(cover: String, skin: ArchSkinTokens, modifier: Modifier = Modifier) {
    val url = if (cover.startsWith("users/")) {
        com.arch.sns.core.domain.graph.GraphWire.thumbOf(cover)
    } else {
        cover
    }
    when (skin.cover) {
        CoverSlot.Round -> {
            com.arch.sns.core.ui.RemoteImage(
                url,
                modifier
                    .clip(CircleShape)
                    .border(1.5.dp, ArchColors.skyGlow, CircleShape),
                contentDescription = null,
            )
        }
        CoverSlot.Polaroid -> {
            Box(
                modifier
                    .graphicsLayer { rotationZ = 4f }
                    .background(Color(0xFFF4F1E8))
                    .padding(top = 1.5.dp, start = 1.5.dp, end = 1.5.dp, bottom = 3.5.dp),
            ) {
                com.arch.sns.core.ui.RemoteImage(
                    url,
                    Modifier.fillMaxSize().clip(RoundedCornerShape(1.dp)),
                    contentDescription = null,
                )
            }
        }
    }
}

/** 다이어리: 오늘 = 손으로 그린 동그라미(채움 대신 살짝 비뚤 링). */
@Composable
internal fun DiaryTodayRing(size: Dp, accent: Color, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(size)
            .drawBehind {
                val pad = 1.dp.toPx()
                drawOval(
                    color = accent.copy(alpha = 0.85f),
                    topLeft = Offset(pad * 0.6f, pad * 1.2f),
                    size = Size(this.size.width - pad * 1.8f, this.size.height - pad * 1.6f),
                    style = Stroke(width = 1.6.dp.toPx()),
                )
                drawOval(
                    color = accent.copy(alpha = 0.35f),
                    topLeft = Offset(pad * 1.4f, pad * 0.5f),
                    size = Size(this.size.width - pad * 2.2f, this.size.height - pad * 1.4f),
                    style = Stroke(width = 1.dp.toPx()),
                )
            },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** 점 모눈 종이(가벼운 점 격자). */
internal fun Modifier.dottedPaperBackdrop(dot: Color): Modifier = this.drawBehind {
    val step = 10.dp.toPx()
    var y = step * 0.5f
    while (y < size.height) {
        var x = step * 0.5f
        while (x < size.width) {
            drawCircle(color = dot, radius = 0.9.dp.toPx(), center = Offset(x, y))
            x += step
        }
        y += step
    }
}
