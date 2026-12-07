package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.RecordPath

/**
 * 옮기기(2026-12-07 다시, 파일 탐색기처럼): [child]를 넣을 기록(폴더)을 고르는 창.
 *
 * - 위: 제목 `옮기기`와 옮기는 기록(분류 + 타이틀), 찾기 칸.
 * - 경로 줄: `처음 › 여행 › 제주 1일차`. 누르면 그 단계로 올라간다. 처음 열면 **지금 있는 곳**(지금 상위).
 * - 목록: 지금 단계의 기록. 하위가 있으면 폴더 기호(분류 색)와 하위 수, 없으면 파일 기호. 누르면 그 안으로.
 *   옮기는 기록 자신은 흐리게(들어갈 수 없음). 고칠 수 없는 기록은 들어갈 수 있지만 그곳으로는 못 옮긴다.
 * - 아래: [취소] [여기로 옮기기]. 처음(맨 위)·지금 있는 곳·고칠 수 없는 곳이면 버튼이 흐리고 이유를 버튼 글자로.
 * - 찾기에 글자를 치면 경로 대신 찾은 기록 목록(아래 줄에 경로). 누르면 그 기록 안으로 이동하고 찾기를 비운다.
 */
@Composable
internal fun MovePickerDialog(
    graph: ConnectionGraph,
    child: RecordPath.Group,
    canEdit: (GraphBlock) -> Boolean,
    onPick: (RecordPath.Group) -> Unit,
    onDismiss: () -> Unit,
) {
    val mine = remember(graph, child.latest.id) {
        RecordPath.subtree(graph, child.latest, allInstances = true).map { graph.repOf(it.id) }.toSet() +
            child.instances.map { graph.repOf(it.id) }
    }
    val parentRep = remember(graph, child.latest.id) { graph.parentOf(child.latest)?.let { graph.repOf(it.id) } }
    fun chainOf(b: GraphBlock?): List<RecordPath.Group> =
        if (b == null) emptyList() else (graph.ancestors(b).reversed() + b).map { RecordPath.groupOf(graph, it) }
    // 지금 있는 곳(상위)에서 시작. 비어 있으면 처음(맨 위).
    var stack by remember(child.latest.id) { mutableStateOf(chainOf(graph.parentOf(child.latest))) }
    var q by remember { mutableStateOf("") }
    val here = stack.lastOrNull()
    val rows = remember(graph, here?.latest?.id) {
        if (here == null) RecordPath.roots(graph) else RecordPath.childrenAll(graph, here)
    }
    val found = remember(graph, q) {
        val t = q.trim()
        if (t.isEmpty()) emptyList()
        else RecordPath.groups(graph, graph.blocks)
            .filter { g -> graph.repOf(g.latest.id) !in mine && (g.latest.title.contains(t, ignoreCase = true) || g.latest.keyword.contains(t.removePrefix("@"), ignoreCase = true)) }
            .take(40)
    }
    val hereRep = here?.let { graph.repOf(it.latest.id) }
    val blocked: String? = when {
        here == null -> "폴더를 골라 주세요"
        hereRep == parentRep -> "지금 여기 있어요"
        !canEdit(here.latest) -> "고칠 수 없는 기록이에요"
        else -> null
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Paper.bg).padding(top = 18.dp, bottom = 12.dp)) {
            // 머리: 옮기는 기록
            Text("옮기기", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp))
            Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                KindTag(child.latest.keyword)
                Text(child.latest.title.ifBlank { "제목 없음" }, color = Paper.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // 찾기
            Box(
                Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .border(1.dp, Paper.line, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 9.dp),
            ) {
                if (q.isEmpty()) Text("폴더 찾기", color = Paper.faint, fontSize = 14.sp)
                BasicTextField(q, { q = it }, singleLine = true, textStyle = TextStyle(fontSize = 14.sp, color = Paper.ink), cursorBrush = SolidColor(Paper.ink), modifier = Modifier.fillMaxWidth())
            }
            if (q.isBlank()) {
                // 경로 줄
                val crumbScroll = rememberScrollState()
                LaunchedEffect(stack.size) { crumbScroll.animateScrollTo(crumbScroll.maxValue) }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(crumbScroll).padding(start = 12.dp, end = 16.dp, top = 10.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PickerCrumb("처음", here == null) { stack = emptyList() }
                    stack.forEachIndexed { i, g ->
                        Icon(GraphIcons.ChevronRight, contentDescription = null, tint = Paper.faint, modifier = Modifier.size(16.dp))
                        PickerCrumb(g.latest.title.ifBlank { "제목 없음" }, i == stack.lastIndex) { stack = stack.take(i + 1) }
                    }
                }
                HorizontalDivider(color = Paper.line)
            } else {
                Spacer(Modifier.height(8.dp))
            }
            LazyColumn(Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 380.dp)) {
                if (q.isNotBlank()) {
                    if (found.isEmpty()) item { Empty("찾는 기록이 없어요") }
                    items(found, key = { "f" + it.latest.id }) { g ->
                        val path = remember(graph, g.latest.id) { graph.ancestors(g.latest).reversed().joinToString(" › ") { it.title } }
                        FolderRow(graph, g, sub = path.ifBlank { "처음" }, dim = false) {
                            stack = chainOf(g.latest); q = ""
                        }
                    }
                } else {
                    if (rows.isEmpty()) item { Empty("비어 있어요. 여기로 옮기면 이 기록이 폴더가 돼요") }
                    items(rows, key = { it.latest.id }) { g ->
                        val self = graph.repOf(g.latest.id) in mine
                        FolderRow(graph, g, sub = if (self) "옮기는 기록" else null, dim = self || !canEdit(g.latest)) {
                            if (!self) stack = stack + g
                        }
                    }
                }
            }
            HorizontalDivider(color = Paper.line)
            // 아래 버튼
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "취소", color = Paper.sub, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Paper.chip).clickable(onClick = onDismiss)
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                )
                val ok = blocked == null && q.isBlank()
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .background(if (ok) Paper.accent else Paper.chip)
                        .then(if (ok) Modifier.clickable { here?.let(onPick) } else Modifier)
                        .padding(vertical = 12.dp)
                        .semantics { contentDescription = if (ok) "${here?.latest?.title} 안으로 옮기기" else (blocked ?: "폴더를 골라 주세요") },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (ok) "여기로 옮기기" else (blocked ?: "폴더를 골라 주세요"),
                        color = if (ok) Paper.accentInk else Paper.faint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    )
                }
            }
        }
    }
}

/** 분류 표(확장자): 고정폭 작은 글자, 분류 색. */
@Composable
private fun KindTag(keyword: String) {
    if (keyword.isBlank()) return
    Text(
        keyword, color = GraphColors.keyword(keyword), fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, maxLines = 1,
        modifier = Modifier.padding(end = 6.dp),
    )
}

@Composable
private fun PickerCrumb(label: String, current: Boolean, onClick: () -> Unit) {
    Text(
        label, color = if (current) Paper.ink else Paper.sub, fontSize = 13.sp,
        fontWeight = if (current) FontWeight.Bold else FontWeight.Medium, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = !current, onClick = onClick).padding(horizontal = 6.dp, vertical = 4.dp),
    )
}

/** 한 줄: 폴더/파일 기호, 분류 + 타이틀, 아래 [sub], 오른쪽 하위 수와 `›`. */
@Composable
private fun FolderRow(graph: ConnectionGraph, g: RecordPath.Group, sub: String?, dim: Boolean, onClick: () -> Unit) {
    val b = g.latest
    val kids = remember(graph, b.id) { RecordPath.childrenAll(graph, g).size }
    val kc = GraphColors.keyword(b.keyword)
    Row(
        Modifier.fillMaxWidth().alpha(if (dim) 0.45f else 1f).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(kc.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (kids > 0) GraphIcons.Folder else GraphIcons.File, contentDescription = null, tint = kc, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                KindTag(b.keyword)
                Text(b.title.ifBlank { "제목 없음" }, color = Paper.ink, fontSize = 15.sp, fontFamily = SerifFamily, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!sub.isNullOrBlank()) Text(sub, color = Paper.faint, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (kids > 0) Text("$kids", color = Paper.faint, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
        Icon(GraphIcons.ChevronRight, contentDescription = null, tint = Paper.faint, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun Empty(text: String) {
    Text(text, color = Paper.sub, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp))
}
