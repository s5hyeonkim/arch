package com.arch.sns.feature.graph

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.graph.FieldStat
import com.arch.sns.core.domain.graph.RecordStats
import kotlin.math.abs
import kotlin.math.roundToInt

/** 숫자를 보기 좋게: 정수는 천 단위 쉼표, 아니면 소수 한두 자리. */
internal fun statNumber(d: Double): String =
    if (abs(d - d.roundToInt()) < 1e-9) "%,d".format(d.roundToInt()) else "%,.2f".format(d).trimEnd('0').trimEnd('.')

/** 원·엔은 정수로 반올림해 보인다. */
private fun withUnit(d: Double, unit: String) = statNumber(if (unit == "원" || unit == "엔") Math.round(d).toDouble() else d) + unit

/** 같은 기록 요약 한 줄: "2번 · 약 21일마다 · 가격 평균 1,440엔". */
internal fun statSummary(s: RecordStats): String = buildList {
    add("${s.count}번")
    s.everyDays?.let { add(if (it < 1) "하루에 여러 번" else "약 ${it.roundToInt()}일마다") }
    (s.fields.firstOrNull { it is FieldStat.Numeric } as? FieldStat.Numeric)?.let { add("${it.key} 평균 ${withUnit(it.average, it.unit)}") }
}.joinToString(" · ")

/** 블록 시트 같은 기록 묶음 안: 요약 한 줄과 "통계 ›"(2026-11-11 통계 페이지로. 예전 펼침 카드는 페이지로 옮김). */
@Composable
internal fun RecordStatsBlock(s: RecordStats, onStats: (() -> Unit)? = null) {
    var open by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(statSummary(s), color = Paper.ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
        if (onStats != null) {
            StatsIconButton(onStats)
        } else if (s.fields.isNotEmpty()) {
            Text(
                if (open) "통계 접기 ▴" else "통계 보기 ▾",
                color = Paper.accentInk,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable { open = !open }.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
    if (open) {
        s.fields.forEach { f ->
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(10.dp)).background(Paper.bg).padding(12.dp)) {
                when (f) {
                    is FieldStat.Numeric -> NumericCard(f)
                    is FieldStat.Frequent -> FrequentCard(f)
                }
            }
        }
    }
}

@Composable
private fun NumericCard(f: FieldStat.Numeric) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(f.key, color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        val up = f.change > 0
        if (f.change != 0.0) {
            Text(
                (if (up) "▲ " else "▼ ") + withUnit(abs(f.change), f.unit),
                color = if (up) Color(0xFF2F7D4F) else Color(0xFFB4442F),
                fontSize = 12.sp,
            )
        }
    }
    val parts = buildList {
        add("평균 ${withUnit(f.average, f.unit)}")
        add("최저 ${withUnit(f.min, f.unit)}")
        add("최고 ${withUnit(f.max, f.unit)}")
        if (f.kind == "money") add("합계 ${withUnit(f.total, f.unit)}")
    }
    Text(parts.joinToString(" · "), color = Paper.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp, bottom = 6.dp))
    if (f.points.size >= 2) Spark(f.points.map { it.second })
}

/** 작은 꺾은선(처음 → 지금). 마지막 점을 크게. */
@Composable
private fun Spark(values: List<Double>) {
    val ink = Paper.accentInk
    Canvas(Modifier.fillMaxWidth().height(36.dp)) {
        val lo = values.min()
        val hi = values.max()
        val span = (hi - lo).takeIf { it > 0 } ?: 1.0
        val pad = 4.dp.toPx()
        fun pt(i: Int) = Offset(
            pad + (size.width - pad * 2) * i / (values.size - 1),
            pad + (size.height - pad * 2) * (1f - ((values[i] - lo) / span).toFloat()),
        )
        val path = Path().apply { values.indices.forEach { i -> if (i == 0) moveTo(pt(i).x, pt(i).y) else lineTo(pt(i).x, pt(i).y) } }
        drawPath(path, ink.copy(alpha = 0.8f), style = Stroke(width = 1.5.dp.toPx()))
        values.indices.forEach { i -> drawCircle(ink, if (i == values.lastIndex) 3.5.dp.toPx() else 2.dp.toPx(), pt(i)) }
    }
}

@Composable
private fun FrequentCard(f: FieldStat.Frequent) {
    Text(f.key, color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
    val most = f.top.first().second.toFloat()
    f.top.forEach { (value, n) ->
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(value, color = Paper.ink, fontSize = 12.sp, maxLines = 1, modifier = Modifier.width(96.dp))
            Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(Paper.line)) {
                Box(Modifier.fillMaxWidth(n / most).height(8.dp).clip(RoundedCornerShape(4.dp)).background(Paper.accent))
            }
            Text("  ${n}번", color = Paper.sub, fontSize = 11.sp)
        }
    }
}


/** 통계 페이지로 가는 그래프 버튼(2026-11-11, "통계 ›" 글자 대신). [onDark]면 어두운 원자 보기 위. */
@Composable
internal fun StatsIconButton(onClick: () -> Unit, onDark: Boolean = false) {
    Box(
        Modifier.size(30.dp).clip(androidx.compose.foundation.shape.CircleShape)
            .background(if (onDark) Paper.bg.copy(alpha = 0.95f) else Color(0xFFEEF4F8))
            .clickable(onClick = onClick)
            .semantics { contentDescription = "통계" },
        contentAlignment = Alignment.Center,
    ) { androidx.compose.material3.Icon(GraphIcons.Chart, contentDescription = null, tint = Paper.accentInk, modifier = Modifier.size(17.dp)) }
}
