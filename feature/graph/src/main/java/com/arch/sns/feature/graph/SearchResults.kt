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
import com.arch.sns.core.domain.graph.GraphBlock

/**
 * 연결 화면 찾기 결과(2026-11-14). 종류만 먼저 보이고 눌러 들어가던 단계를 없애고, **기록마다 종류와 타이틀을 바로** 보인다.
 * 한 줄: 종류 색 점 · 타이틀(굵게, 한 줄) / 그 아래 `@종류` 꼬리표 · 상위 경로 · 검색어가 나온 곳(`#노즈 복숭아`).
 * 같은 기록(종류 + 타이틀)은 한 줄로 모으고 개수(×3). 타이틀에 나온 기록이 먼저, 그다음 최근 순. 누르면 원자 보기.
 */
data class SearchRow(val block: GraphBlock, val count: Int, val path: String, val where: String?, val inTitle: Boolean)

fun searchRowsOf(graph: ConnectionGraph, query: String): List<SearchRow> {
    val hits = graph.search(query)
    if (hits.isEmpty()) return emptyList()
    val w = ConnectionGraph.normalize(query)
    return hits.groupBy { it.block.keyword to ConnectionGraph.normalize(it.block.title) }.values.map { same ->
        val newest = same.maxBy { it.block.createdAt }
        val inTitle = same.any { ConnectionGraph.TITLE in it.places }
        // 검색어가 타이틀 밖에서 나왔으면 그 칸과 값을 한 줄로 보인다.
        val where = if (inTitle) null else same.firstNotNullOfOrNull { h ->
            h.places.firstOrNull { it != ConnectionGraph.TITLE }?.let { place ->
                val key = place.removePrefix("#")
                val text = h.block.fields.firstOrNull { it.key == key && ConnectionGraph.normalize(it.text).contains(w) }?.text
                    ?: h.block.links.firstOrNull { it.key == key }?.label
                if (text.isNullOrBlank()) place else "$place ${text.take(30)}"
            }
        }
        val path = generateSequence(graph.parentOf(newest.block)) { graph.parentOf(it) }.take(3).toList().reversed().joinToString(" › ") { it.title }
        SearchRow(newest.block, same.size, path, where, inTitle)
    }.sortedWith(compareByDescending<SearchRow> { it.inTitle }.thenByDescending { it.block.createdAt })
}

@Composable
fun SearchResults(graph: ConnectionGraph, query: String, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val rows = remember(graph, query) { searchRowsOf(graph, query) }
    if (query.isBlank()) return
    LazyColumn(modifier, contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            Text(
                if (rows.isEmpty()) "'$query'이 들어간 기록이 없어요" else "기록 ${rows.size}개",
                color = GraphColors.muted, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 4.dp),
            )
        }
        items(rows, key = { it.block.id }) { r -> ResultRow(r) { onOpen(r.block.id) } }
    }
}

@Composable
private fun ResultRow(r: SearchRow, onClick: () -> Unit) {
    val color = GraphColors.keyword(r.block.keyword)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xD9131B33)).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // 첫 줄: 타이틀만(종류와 겹치지 않게 따로 줄을 둔다)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(r.block.title, color = GraphColors.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (r.count > 1) Text("  ×${r.count}", color = GraphColors.muted, fontSize = 12.sp)
            }
            // 둘째 줄: @종류 꼬리표 · 상위 경로 · 나온 곳
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "@${r.block.keyword}",
                    color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(color.copy(alpha = 0.16f)).padding(horizontal = 7.dp, vertical = 2.dp),
                )
                val tail = listOfNotNull(r.path.takeIf { it.isNotEmpty() }, r.where).joinToString("  ·  ")
                if (tail.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    Text(tail, color = GraphColors.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Text("›", color = GraphColors.muted, fontSize = 18.sp, modifier = Modifier.padding(start = 8.dp))
    }
}
