package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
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
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.graph.KeyValueHints

/*
 * 키·값 입력 도움(2026-11-10). 새 기록과 원자 보기 편집이 함께 쓴다.
 * - 키 칸에 초점: 전에 쓴 키(같은 종류 먼저)와 자료형을 칩으로. 고르면 자료형도 따른다.
 * - 값 칸에 초점(텍스트·리스트): 그 키에 전에 적은 값. 리스트는 고른 항목을 이어 붙인다.
 * - 키 칸에 `저자: 헤르만 헤세`를 치면 키와 값으로 나누고 값 칸으로 넘어간다.
 */

internal const val PART_KEY = "key"
internal const val PART_VALUE = "value"

/** 키 후보를 고르면 이름과 자료형(통화·만점·표 크기 포함)을 그대로 따른다. 적어 둔 값은 남긴다. */
internal fun EditRow.withKeyHint(s: KeyValueHints.KeySuggestion): EditRow {
    val f = s.field
    return copy(
        key = s.key,
        kind = s.kind,
        original = null,
        targets = emptyList(),
        code = if (s.kind == "money") GraphWire.moneyCode(f) else code,
        max = GraphWire.typeInt(f, "max") ?: max,
        rows = GraphWire.typeInt(f, "rows") ?: rows,
        cols = GraphWire.typeInt(f, "cols") ?: cols,
    )
}

/**
 * 키 칸에 친 글자를 반영한다. `키: 값`이면 나누고(두 번째 값 = true), 그 키를 전에 썼고 아직 자료형을 안 골랐으면(텍스트) 그 자료형을 따른다.
 */
internal fun typedKey(r: EditRow, typed: String, graph: ConnectionGraph, keyword: String, others: Set<String>): Pair<EditRow, Boolean> {
    val (k, v) = KeyValueHints.splitKeyValue(typed) ?: return r.copy(key = typed) to false
    val base = r.copy(key = k, text = v.ifEmpty { r.text })
    val known = KeyValueHints.keySuggestions(graph, keyword, k, others, limit = 20).firstOrNull { it.key == k }
    val row = if (known != null && r.kind == "text" && known.kind != "table" && known.kind != "place") base.withKeyHint(known).copy(text = base.text) else base
    return row to true
}

internal fun otherKeys(d: EditDraft, i: Int): Set<String> =
    d.rows.filterIndexed { j, _ -> j != i }.map { it.key.trim() }.filter { it.isNotEmpty() }.toSet()

/** 키 칸 아래 후보 줄. */
@Composable
internal fun KeyHints(i: Int, r: EditRow, d: EditDraft, graph: ConnectionGraph, keyword: String, onRow: (EditRow) -> Unit) {
    if (d.active != i || d.part != PART_KEY || r.kind == "parent" || r.kind == "block") return
    val others = otherKeys(d, i)
    val list = remember(graph, keyword, r.key, others) { KeyValueHints.keySuggestions(graph, keyword, r.key, others) }
        .filter { (it.key != r.key.trim() || it.kind != r.kind) && it.kind != "place" }
    if (list.isEmpty()) return
    HintStrip("전에 쓴 키") {
        list.forEach { s -> HintChip(s.key, kindName(s.kind), strong = s.sameKeyword) { onRow(r.withKeyHint(s)) } }
    }
}

/** 값 칸 아래 후보 줄(텍스트·리스트). 장소는 장소 칸이 최근 장소를 따로 보여 준다. */
@Composable
internal fun ValueHints(i: Int, r: EditRow, d: EditDraft, graph: ConnectionGraph, onRow: (EditRow) -> Unit) {
    if (d.active != i || d.part != PART_VALUE || (r.kind != "text" && r.kind != "items")) return
    val list = remember(graph, r.key, r.kind, r.text) { KeyValueHints.valueSuggestions(graph, r.key, r.kind, r.text) }
    if (list.isEmpty()) return
    HintStrip("전에 적은 값") {
        list.forEach { s ->
            HintChip(s.text, if (s.uses > 1) "${s.uses}번" else null) {
                onRow(r.copy(text = if (r.kind == "items") KeyValueHints.applyItem(r.text, s.text) else s.text))
            }
        }
    }
}

/** 장소 칸의 최근 장소(카카오 id가 있는 것만, 고르면 그대로 확인된 장소). */
internal fun recentPlaces(graph: ConnectionGraph, r: EditRow): List<KeyValueHints.ValueSuggestion> =
    if (r.kind != "place") emptyList() else KeyValueHints.valueSuggestions(graph, r.key, "place", r.text, limit = 3).filter { it.place != null }

@Composable
private fun HintStrip(label: String, content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Paper.sub, fontSize = 11.sp)
        content()
    }
}

@Composable
private fun HintChip(text: String, sub: String?, strong: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(999.dp)).background(if (strong) Color(0xFFEEF4F8) else Paper.chip).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (strong) {
            Box(Modifier.size(5.dp).clip(CircleShape).background(Paper.accentInk))
            Text(" ", fontSize = 12.sp)
        }
        Text(text, color = Paper.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        sub?.let { Text(" · $it", color = Paper.sub, fontSize = 11.sp, maxLines = 1) }
    }
}
