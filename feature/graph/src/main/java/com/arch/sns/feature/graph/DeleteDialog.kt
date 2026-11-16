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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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

private val Danger = Color(0xFFD64545)

/**
 * 기록 삭제 창(2026-11-10 다시 그림). 원자 보기 카드의 휴지통.
 * 위에서부터: 빨간 휴지통 원 · "기록을 지울까요?" · 지울 기록 카드(종류 색 점, 종류, 번호, 타이틀) ·
 * 일어날 일 목록(하위, 가리키던 링크, 건 링크, 같은 기록) · "지우면 되돌릴 수 없어요" · 취소 / 지우기.
 */
@Composable
internal fun DeleteDialog(
    block: GraphBlock,
    graph: ConnectionGraph,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    /** 하위까지 모두 지우기(2026-11-16). 하위가 있고 지울 수 있으면 버튼이 하나 더. */
    onDeleteAll: (() -> Unit)? = null,
) {
    val kids = graph.children[block.id].orEmpty().size
    val below = graph.descendantCount(block)
    val both = kids > 0 && onDeleteAll != null
    val inbound = graph.blocks.count { o -> o.id != block.id && o.links.any { block.id in it.targetIds } }
    val outbound = block.links.sumOf { it.targetIds.size }
    val same = graph.sameRecords(block).size
    val effects = listOfNotNull(
        // 하위까지 지울지 버튼으로 고르면(2026-11-16) 이 줄은 두지 않는다.
        Triple("↳", "하위 기록 ", "${kids}개" to "는 상위 없이 남아요").takeIf { kids > 0 && !both },
        Triple("⛓", "가리키던 링크 ", "${inbound}개" to "는 글자만 남아요").takeIf { inbound > 0 },
        Triple("→", "이 기록이 건 링크 ", "${outbound}개" to "도 사라져요").takeIf { outbound > 0 },
        Triple("≡", "같은 기록 ", "${same}개" to " 중 이 기록만 지워져요").takeIf { same > 1 },
    ).ifEmpty { listOf(Triple("·", "연결된 기록이 없어 이 기록만 지워져요", "" to "")) }

    Dialog(onDismissRequest = onCancel) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper.bg).padding(horizontal = 18.dp).padding(top = 22.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(Color(0xFFFBE9E7)), contentAlignment = Alignment.Center) {
                Icon(GraphIcons.Trash, contentDescription = null, tint = Danger, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text("기록을 지울까요?", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            // 지울 기록
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper.white)
                    .border(1.dp, Color(0xFFE7E3DD), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(GraphColors.keyword(block.keyword)))
                Spacer(Modifier.width(10.dp))
                Column {
                    Row {
                        Text(block.keyword, color = Paper.ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text("  ${no(block)}", color = Paper.sub, fontSize = 11.sp)
                    }
                    Text(block.title, color = Paper.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = SerifFamily, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(10.dp))
            // 일어날 일
            effects.forEachIndexed { i, (icon, head, tail) ->
                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFEFEBE5)))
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
                        color = Color(0xFF3C3A36),
                        fontSize = 13.sp,
                    )
                }
            }
            Text("지우면 되돌릴 수 없어요", color = Danger, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp, bottom = 14.dp))
            if (both) {
                // 하위가 있으면 두 갈래(2026-11-16): 하위까지 모두, 또는 이 기록만(하위는 상위 없이 남음).
                DialogButton("하위까지 모두 지우기 (${below + 1}개)", Danger, Color.White, Modifier.fillMaxWidth(), onDeleteAll!!)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DialogButton("취소", Paper.chip, Paper.ink, Modifier.weight(1f), onCancel)
                    DialogButton("이 기록만", Color(0xFFFBE9E7), Danger, Modifier.weight(1f), onDelete)
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DialogButton("취소", Paper.chip, Paper.ink, Modifier.weight(1f), onCancel)
                    DialogButton("지우기", Danger, Color.White, Modifier.weight(1f), onDelete)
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
