package com.arch.sns.feature.graph

import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.domain.graph.RecordPath

@Composable
internal fun IconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    on: Boolean = false,
    /** 번개처럼 잘 보이게 하늘색 원 + 먹색 아이콘(2026-11-17). */
    accent: Boolean = false,
    /** 도구 줄(12-08): 칸 너비를 기호의 보이는 폭 + 양옆 [ToolInk.SIDE]로 맞춰 기호 사이 간격을 고르게. */
    snug: Boolean = false,
    onClick: () -> Unit,
) {
    val tint = when {
        accent -> Paper.accentInk
        on -> Paper.accent
        else -> GraphColors.label.copy(alpha = 0.8f)
    }
    val iconSize = GraphIcons.toolSize(icon)
    val ink = if (snug && !accent) ToolInk.of(icon, iconSize) else null
    Box(
        Modifier
            .then(if (ink != null) Modifier.size(width = ink.width.dp, height = 36.dp).clip(RoundedCornerShape(10.dp)) else Modifier.size(36.dp).clip(CircleShape))
            .then(if (accent) Modifier.background(Paper.accent) else Modifier)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon, contentDescription = null, tint = tint,
            modifier = Modifier.then(if (ink != null) Modifier.offset(x = (-ink.shift).dp) else Modifier).size(iconSize.dp),
        )
    }
}

/**
 * 도구 줄 기호의 보이는 폭(12-08). 기호마다 그림이 24칸 안에서 차지하는 가로 범위가 달라(재생 삼각형은 8~19, 트로피는 3~21)
 * 36dp 칸을 같게 두면 눈에 보이는 간격이 들쭉날쭉했다. 칸 = 보이는 폭 + 양옆 [SIDE], 그림 가운데를 칸 가운데로.
 */
internal object ToolInk {
    const val SIDE = 8f
    class Ink(val width: Float, val shift: Float)
    private val span = mapOf(
        "play" to (8f to 19f), "movie" to (2f to 22f), "game" to (2.4f to 21.6f), "pause" to (6f to 18f), "cup" to (3f to 21f), "chart" to (5f to 19f),
        "sort" to (3f to 21f), "bolt" to (7.2f to 17f), "shop" to (2f to 22f),
    )
    fun of(icon: androidx.compose.ui.graphics.vector.ImageVector, size: Int): Ink {
        val (l, r) = span[icon.name] ?: (3f to 21f)
        val k = size / 24f
        return Ink(width = (r - l) * k + SIDE * 2, shift = ((l + r) / 2f - 12f) * k)
    }
}

/** 빠른 기록 번개(2026-11-17): 바탕 없이 번개만 밝은 노랑으로(크기는 다른 기호와 같게). 빛무리·테두리·움직임 없음. */
@Composable
internal fun BoltButton(label: String, onClick: () -> Unit) {
    val ink = ToolInk.of(GraphIcons.Bolt, GraphIcons.toolSize(GraphIcons.Bolt))
    Box(
        Modifier
            .size(width = ink.width.dp, height = 36.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(GraphIcons.Bolt, contentDescription = null, tint = com.arch.sns.core.designsystem.ArchColors.starGold, modifier = Modifier.offset(x = (-ink.shift).dp).size(GraphIcons.toolSize(GraphIcons.Bolt).dp)) }
}

/** 처음 화면 머리: `sohyeon의 기록`, 아래 `기록 34  이번 주 13`. 달력 보기면 `이번 달 21`(2026-11-24). */
@Composable
internal fun HomeHead(state: GraphUiState, author: String, modifier: Modifier) {
    val head = remember(state.graph) { RecordPath.head(state.graph, System.currentTimeMillis()) }
    val month = state.pathCalendar
    val thisMonth = remember(state.graph, month) { if (month) RecordPath.thisMonth(state.graph, System.currentTimeMillis()) else 0 }
    val name = author.removePrefix("@").ifBlank { "나" }
    Column(modifier) {
        Text("${name}의 기록", color = GraphColors.label, fontSize = 22.sp, fontFamily = SerifFamily, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Text(
            buildAnnotatedString {
                append("기록 ")
                withStyle(SpanStyle(color = GraphColors.label, fontWeight = FontWeight.Bold)) { append(head.records.toString()) }
                append(if (month) "   이번 달 " else "   이번 주 ")
                withStyle(SpanStyle(color = GraphColors.label, fontWeight = FontWeight.Bold)) { append((if (month) thisMonth else head.thisWeek).toString()) }
            },
            color = GraphColors.muted, fontSize = 11.5.sp,
        )
    }
}

/** 최근 기록: 유리 칸에 원, `@분류`, 타이틀. 칸 수는 [slots](폰 3, 태블릿 5). */
@Composable
internal fun RecentRow(recent: List<RecordPath.Group>, onOpen: (String) -> Unit, modifier: Modifier, slots: Int = 3) {
    if (recent.isEmpty()) return
    Column(modifier) {
        Text("최근 기록", color = GraphColors.muted, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 6.dp, bottom = 8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            recent.forEach { g ->
                val b = g.latest
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                        .background(Brush.verticalGradient(listOf(Glass.copy(alpha = 0.10f), Glass.copy(alpha = 0.05f))))
                        .border(1.dp, Glass.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
                        .clickable { onOpen(b.id) }
                        .padding(vertical = 12.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Ball(b, 40.dp)
                    Spacer(Modifier.height(6.dp))
                    Text("@${b.keyword}", color = GraphColors.muted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(b.title, color = GraphColors.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
            }
            repeat((slots - recent.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
        }
    }
}
