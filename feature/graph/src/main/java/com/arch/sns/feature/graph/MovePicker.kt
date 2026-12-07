package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.RecordPath

/**
 * 옮기기(2026-12-07, 폴더 비유): [child]를 넣을 기록(폴더)을 고르는 창. 찾기 칸, 최근 고친 순 목록.
 * 줄: 분류(확장자) 표, 타이틀, 아래 경로(`서울 › 종로`). 자기 자신·자기 하위·지금 상위는 빼고, 내가 고칠 수 있는 것만.
 */
@Composable
internal fun MovePickerDialog(
    graph: ConnectionGraph,
    child: RecordPath.Group,
    canEdit: (com.arch.sns.core.domain.graph.GraphBlock) -> Boolean,
    onPick: (RecordPath.Group) -> Unit,
    onDismiss: () -> Unit,
) {
    var q by remember { mutableStateOf("") }
    val all = remember(graph, child.latest.id) {
        val mine = RecordPath.subtree(graph, child.latest, allInstances = true).map { graph.repOf(it.id) }.toSet() + child.instances.map { graph.repOf(it.id) }
        val parentRep = graph.parentOf(child.latest)?.let { graph.repOf(it.id) }
        graph.blocks.map { graph.repOf(it.id) }.distinct().mapNotNull { graph.byId[it] }
            .filter { b -> graph.repOf(b.id) !in mine && graph.repOf(b.id) != parentRep && canEdit(b) }
            .map { RecordPath.groupOf(graph, it) }
            .sortedByDescending { it.touchedAt }
    }
    val shown = remember(all, q) {
        val t = q.trim()
        if (t.isEmpty()) all else all.filter { g -> g.latest.title.contains(t, ignoreCase = true) || g.latest.keyword.contains(t, ignoreCase = true) }
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Paper.bg).padding(top = 20.dp, bottom = 8.dp)) {
            Text("옮길 곳 고르기", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp))
            Text(
                "${com.arch.sns.core.domain.graph.stats.PathStats.josa(child.latest.title, "을", "를")} 고른 기록 아래로 옮겨요", color = Paper.sub, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp),
            )
            Box(
                Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .border(1.dp, Paper.line, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                if (q.isEmpty()) Text("찾기", color = Paper.faint, fontSize = 14.sp)
                BasicTextField(q, { q = it }, singleLine = true, textStyle = TextStyle(fontSize = 14.sp, color = Paper.ink), cursorBrush = SolidColor(Paper.ink), modifier = Modifier.fillMaxWidth())
            }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                if (shown.isEmpty()) item { Text("옮길 수 있는 기록이 없어요", color = Paper.sub, fontSize = 13.sp, modifier = Modifier.padding(20.dp)) }
                items(shown, key = { it.latest.id }) { g ->
                    val b = g.latest
                    val kc = GraphColors.keyword(b.keyword)
                    val path = remember(graph, b.id) { graph.ancestors(b).reversed().joinToString(" › ") { it.title } }
                    Row(Modifier.fillMaxWidth().clickable { onPick(g) }.padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(kc))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (b.keyword.isNotBlank()) {
                                    Text(b.keyword, color = Paper.sub, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    Spacer(Modifier.width(6.dp))
                                }
                                Text(b.title.ifBlank { "제목 없음" }, color = Paper.ink, fontSize = 15.sp, fontFamily = SerifFamily, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (path.isNotBlank()) Text(path, color = Paper.faint, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Text(
                "취소", color = Paper.sub, fontSize = 14.sp,
                modifier = Modifier.align(Alignment.End).padding(end = 12.dp, top = 4.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onDismiss).padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}
