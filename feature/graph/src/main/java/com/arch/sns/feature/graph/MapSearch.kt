package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.designsystem.ArchColors
import com.arch.sns.core.designsystem.ArchPaper as Paper
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.RecordPath

/**
 * 전체 지도 검색(2026-11-18). 고르면 지도를 닫지 않고 [onLocate]로 그 점으로 확대.
 */
@Composable
internal fun MapSearch(
    graph: ConnectionGraph,
    onLocate: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** 화면 아래에 둘 때(2026-11-19): 넓게, 결과는 입력칸 위로 펼친다. */
    atBottom: Boolean = false,
) {
    var q by remember { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    val hits = remember(graph, q) {
        if (q.isBlank()) emptyList()
        else RecordPath.search(graph, q, within = null).take(8)
    }
    val shape = RoundedCornerShape(12.dp)
    val results: @Composable () -> Unit = {
        if (focused && hits.isNotEmpty()) HitList(hits, shape, Modifier.padding(top = if (atBottom) 0.dp else 6.dp, bottom = if (atBottom) 6.dp else 0.dp)) { id ->
            q = ""
            focused = false
            onLocate(id)
        }
    }
    Column(if (atBottom) modifier.fillMaxWidth().widthIn(max = 420.dp) else modifier.padding(end = 12.dp).widthIn(max = 220.dp)) {
        if (atBottom) results()
        Row(
            Modifier
                .shadow(8.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(shape)
                .background(ArchColors.panel)
                .border(1.dp, ArchColors.starFaint, shape)
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .semantics { contentDescription = "전체 지도에서 찾기" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(GraphIcons.Search, contentDescription = null, tint = GraphColors.label.copy(alpha = 0.7f), modifier = Modifier.size(16.dp).padding(end = 6.dp))
            BasicTextField(
                value = q,
                onValueChange = { q = it },
                singleLine = true,
                textStyle = TextStyle(color = GraphColors.label, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                cursorBrush = SolidColor(Paper.accent),
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { focused = it.isFocused },
                decorationBox = { inner ->
                    if (q.isEmpty()) Text("기록 찾기", color = GraphColors.muted, fontSize = 13.sp)
                    inner()
                },
            )
            if (q.isNotEmpty()) {
                Text(
                    "지우기",
                    color = GraphColors.muted,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { q = "" }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        }
        if (!atBottom) results()
    }
}

@Composable
private fun HitList(hits: List<RecordPath.Group>, shape: androidx.compose.ui.graphics.Shape, modifier: Modifier, onPick: (String) -> Unit) {
            Column(
                modifier
                    .fillMaxWidth()
                    .heightIn(max = 240.dp)
                    .shadow(12.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                    .clip(shape)
                    .background(ArchColors.panelSolid)
                    .border(1.dp, ArchColors.starFaint, shape)
                    .verticalScroll(rememberScrollState()),
            ) {
                hits.forEach { g ->
                    val b = g.latest
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onPick(b.id) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Text(
                            b.title.ifBlank { "제목 없음" },
                            color = GraphColors.label,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "@${b.keyword}",
                            color = GraphColors.muted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
}
