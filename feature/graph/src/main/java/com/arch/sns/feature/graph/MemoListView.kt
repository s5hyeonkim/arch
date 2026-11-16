package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.MemoList

/**
 * 연결 화면 목록 보기(2026-11-16): 메모 앱처럼 최근 고친 순으로 한 줄씩. 같은 기록은 한 줄 ×N.
 * 한 줄: 분류 색 점 · 타이틀 ×N · 오른쪽 언제 / @분류 꼬리표 · 상위 경로. 누르면 [onOpen](원자 보기).
 */
@Composable
fun MemoListView(graph: ConnectionGraph, ids: Set<String>?, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val rows = remember(graph, ids) { MemoList.rows(graph, ids) }
    LazyColumn(
        modifier.background(GraphColors.canvas),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 68.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(rows, key = { it.block.id }) { r -> MemoRow(r) { onOpen(r.block.id) } }
    }
}

@Composable
private fun MemoRow(r: MemoList.Row, onClick: () -> Unit) {
    val b = r.block
    val color = GraphColors.keyword(b.keyword)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xD9131B33)).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(b.title, color = GraphColors.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Spacer(Modifier.weight(1f))
                Text(agoText(r.touchedAt), color = GraphColors.muted, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "@${b.keyword}", color = Color(0xFF0E1426), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(color).padding(horizontal = 7.dp, vertical = 2.dp),
                )
                if (r.path.isNotEmpty()) Text("  " + r.path.joinToString(" › "), color = GraphColors.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
