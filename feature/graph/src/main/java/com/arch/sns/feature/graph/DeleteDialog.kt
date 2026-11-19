package com.arch.sns.feature.graph

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.RecordDetail

private val Danger get() = Paper.error

/**
 * 기록 삭제 창(2026-11-10 다시 그림, 2026-11-17 회차 드롭박스).
 * 같은 기록이 여럿이면 드롭박스로 **모두** 또는 회차(날짜)를 고른다.
 * 하위가 있으면 버튼이 둘(하위까지 / 고른 회차만).
 */
@Composable
internal fun DeleteDialog(
    block: GraphBlock,
    graph: ConnectionGraph,
    onCancel: () -> Unit,
    /** 고른 회차 id들(하위는 안 지움). */
    onDelete: (ids: List<String>) -> Unit,
    /** 고른 회차마다 하위까지. 하위가 하나라도 있으면. */
    onDeleteTree: ((ids: List<String>) -> Unit)? = null,
) {
    // 햅틱(2026-11-18): 꾹 누르기 시작, 끌기 끝, 기준 넘음, 확정에 짧게.
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val rounds = remember(graph, block.id) {
        graph.sameRecords(block).ifEmpty { listOf(block) }.reversed()
    }
    // null = 모두, 아니면 그 회차 id
    var pickId by remember(block.id) { mutableStateOf<String?>(block.id) }
    var menu by remember { mutableStateOf(false) }
    val targets = if (pickId == null) rounds else rounds.filter { it.id == pickId }.ifEmpty { listOf(block) }
    val focus = targets.firstOrNull() ?: block
    val kids = targets.sumOf { graph.children[it.id].orEmpty().size }
    val below = targets.sumOf { graph.descendantCount(it) }
    val both = kids > 0 && onDeleteTree != null
    val targetIds = targets.map { it.id }.toSet()
    val inbound = graph.blocks.count { o -> o.id !in targetIds && o.links.any { link -> link.targetIds.any { it in targetIds } } }
    val outbound = targets.sumOf { it.links.sumOf { l -> l.targetIds.size } }
    val sameN = rounds.size
    val effects = listOfNotNull(
        Triple("↳", "하위 기록 ", "${kids}개" to "는 상위 없이 남아요").takeIf { kids > 0 && !both },
        Triple("⛓", "받은 링크 ", "${inbound}개" to "는 글자만 남아요").takeIf { inbound > 0 },
        Triple("→", "이 기록의 링크 ", "${outbound}개" to "도 사라져요").takeIf { outbound > 0 },
        when {
            sameN <= 1 -> null
            pickId == null -> Triple("≡", "같은 기록 ", "${sameN}개" to "를 모두 지워요")
            else -> Triple("≡", "같은 기록 ", "${sameN}개" to " 중 이 회차만 지워져요")
        },
    ).ifEmpty { listOf(Triple("·", "연결된 기록이 없어 이 기록만 지워져요", "" to "")) }
    val ids = targets.map { it.id }

    Dialog(onDismissRequest = onCancel) {
        // 반응형(2026-11-17): 넓은 화면은 폭 420dp까지, 낮은 화면은 창 안에서 밀기.
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper.bg)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp).padding(top = 22.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(Paper.dangerSoft), contentAlignment = Alignment.Center) {
                Icon(GraphIcons.Trash, contentDescription = null, tint = Danger, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text("기록을 지울까요?", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper.white)
                    .border(1.dp, Paper.border, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(GraphColors.keyword(focus.keyword)))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Row {
                        Text(focus.keyword, color = Paper.ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text("  ${no(focus)}", color = Paper.sub, fontSize = 11.sp)
                    }
                    Text(focus.title, color = Paper.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = SerifFamily, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (sameN > 1) {
                Spacer(Modifier.height(10.dp))
                RoundPick(
                    rounds = rounds,
                    currentId = block.id,
                    pickId = pickId,
                    open = menu,
                    onOpen = { menu = it },
                    onPick = { pickId = it; menu = false },
                )
            }
            Spacer(Modifier.height(10.dp))
            effects.forEachIndexed { i, (icon, head, tail) ->
                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Paper.line))
                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp, horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(20.dp).clip(RoundedCornerShape(6.dp)).background(Paper.chip), contentAlignment = Alignment.Center) {
                        Text(icon, color = Paper.sub, fontSize = 11.sp)
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        buildAnnotatedString {
                            append(head)
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(tail.first) }
                            append(tail.second)
                        },
                        color = Paper.ink,
                        fontSize = 13.sp,
                    )
                }
            }
            Text("지우면 되돌릴 수 없어요", color = Danger, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp, bottom = 14.dp))
            if (both) {
                val n = below + targets.size
                DialogButton("하위까지 모두 지우기 (${n}개)", Danger, Paper.onInk, Modifier.fillMaxWidth()) { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.Confirm); onDeleteTree!!(ids) }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DialogButton("취소", Paper.chip, Paper.ink, Modifier.weight(1f), onCancel)
                    DialogButton(if (pickId == null) "회차만 (${targets.size})" else "이 회차만", Paper.dangerSoft, Danger, Modifier.weight(1f)) { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.Confirm); onDelete(ids) }
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DialogButton("취소", Paper.chip, Paper.ink, Modifier.weight(1f), onCancel)
                    DialogButton(if (pickId == null) "모두 지우기 (${targets.size})" else "지우기", Danger, Paper.onInk, Modifier.weight(1f)) { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.Confirm); onDelete(ids) }
                }
            }
        }
    }
}

/** 같은 기록 회차 고르기(2026-11-17): 모두 · 날짜별 회차. */
@Composable
private fun RoundPick(
    rounds: List<GraphBlock>,
    currentId: String,
    pickId: String?,
    open: Boolean,
    onOpen: (Boolean) -> Unit,
    onPick: (String?) -> Unit,
) {
    val label = when (pickId) {
        null -> "모두 (${rounds.size}개)"
        else -> {
            val b = rounds.find { it.id == pickId }
            val date = b?.let { RecordDetail.shortDate(it.createdAt) }.orEmpty()
            if (pickId == currentId) "$date · 이 회차" else date
        }
    }
    Column(Modifier.fillMaxWidth()) {
        Text("지울 회차", color = Paper.sub, fontSize = 11.sp, modifier = Modifier.padding(start = 2.dp, bottom = 4.dp))
        Box {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper.white)
                    .border(1.dp, Paper.border, RoundedCornerShape(12.dp))
                    .clickable { onOpen(true) }
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(if (open) "▴" else "▾", color = Paper.sub, fontSize = 12.sp)
            }
            DropdownMenu(
                expanded = open,
                onDismissRequest = { onOpen(false) },
                containerColor = Paper.white,
                modifier = Modifier.heightIn(max = 280.dp),
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            "모두 (${rounds.size}개)",
                            color = Paper.ink,
                            fontSize = 14.sp,
                            fontWeight = if (pickId == null) FontWeight.Bold else FontWeight.Normal,
                        )
                    },
                    onClick = { onPick(null) },
                )
                rounds.forEachIndexed { i, b ->
                    val date = RecordDetail.shortDate(b.createdAt)
                    val mark = buildString {
                        append(date)
                        if (i == 0) append(" · 최근")
                        if (b.id == currentId) append(" · 이 회차")
                    }
                    DropdownMenuItem(
                        text = {
                            Text(
                                mark,
                                color = Paper.ink,
                                fontSize = 14.sp,
                                fontFamily = SerifFamily,
                                fontWeight = if (pickId == b.id) FontWeight.Bold else FontWeight.Normal,
                            )
                        },
                        onClick = { onPick(b.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DialogButton(text: String, bg: Color, fg: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(bg).clickable(onClick = onClick).padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
}
