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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.graph.RecordTable
import com.arch.sns.core.domain.graph.ScopeFields

/**
 * 표 위 선택 칸 필터 칩(2026-12-07): 한 분류 표를 볼 때, 단일·다중 선택 칸마다 한 줄
 * `분위기  [조용함 3] [시끄러움 2]`. 칩을 누르면 그 옵션을 고른 줄만(여럿 고르면 하나라도). 다른 칸 칩을 누르면 그 칸으로 바뀐다
 * (거르기는 한 칸씩). 거르는 중이면 줄 끝 `모두`. 열 머리 패널의 거르기와 같은 값.
 */
@Composable
internal fun TableFilterBar(sheet: RecordTable.Sheet, ops: TableOps, modifier: Modifier = Modifier) {
    val cols = sheet.columns.filter { it.kind in ScopeFields.choiceKinds }
    if (cols.isEmpty()) return
    val counts = ops.choiceCounts[hideKey(sheet)].orEmpty()
    val active = ops.filterOf(sheet)
    Column(modifier.fillMaxWidth().padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        cols.forEach { c ->
            val opts = counts[c.key].orEmpty()
            if (opts.isEmpty()) return@forEach
            val chosen = active?.takeIf { it.key == c.key }?.values.orEmpty()
            val owner = sheet.rows.firstOrNull { r -> r.group.latest.wire.any { it["key"] == c.key } }?.group?.latest
            val def = owner?.let { ScopeFields.defFor(it, c.key) { id -> ops.blockOf(id) } }
            val names = def?.let { GraphWire.optionsOf(it) }.orEmpty()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    c.key, color = GraphColors.muted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 72.dp).padding(end = 8.dp),
                )
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    opts.forEach { (o, n) ->
                        val on = o in chosen
                        val i = names.indexOf(o).let { if (it < 0) names.size else it }
                        val col = optionColor(def?.let { GraphWire.optionColor(it, o, i) } ?: com.arch.sns.core.domain.graph.OptionColors.defaultFor(i))
                        Row(
                            Modifier.height(30.dp).clip(RoundedCornerShape(999.dp))
                                .background(if (on) col else Color.Transparent)
                                .border(if (on) 1.5.dp else 1.dp, if (on) Paper.ink.copy(alpha = 0.3f) else GraphColors.label.copy(alpha = 0.28f), RoundedCornerShape(999.dp))
                                .clickable {
                                    val next = if (on) chosen - o else chosen + o
                                    ops.setFilter(sheet, if (next.isEmpty()) null else RecordTable.ChoiceFilter(c.key, next))
                                }
                                .padding(horizontal = 10.dp)
                                .semantics { contentDescription = "${c.key} $o ${n}줄" + if (on) ", 고름" else "" },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (!on) { Box(Modifier.size(7.dp).clip(CircleShape).background(col)); Spacer(Modifier.width(5.dp)) }
                            // 글자색(12-09): 고르지 않은 칩은 바탕(밤하늘·종이) 위라 화면 글자색, 고른 칩은 옅은 옵션 색 위라 먹색.
                            Text(o, color = if (on) Paper.ink else GraphColors.label, fontSize = 12.5.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
                            Text(" $n", color = if (on) Paper.sub else GraphColors.muted, fontSize = 11.sp)
                        }
                    }
                    if (chosen.isNotEmpty()) {
                        Text(
                            "모두", color = PathPaint.current.accentText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { ops.setFilter(sheet, null) }.padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}
