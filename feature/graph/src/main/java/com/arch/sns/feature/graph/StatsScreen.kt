package com.arch.sns.feature.graph

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.FieldStat
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.RecordStats
import com.arch.sns.core.domain.graph.StatsPage
import com.arch.sns.core.domain.graph.StatsPeriod
import com.arch.sns.core.domain.graph.StatsRange
import com.arch.sns.core.domain.graph.StatsScope
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * 통계 페이지(2026-11-11, 명세 "통계 페이지"). 기록 하나에서 연다. 전체 화면 창.
 * 위: ← 통계 · 종류 색 점과 대상. 범위 칩(같은 기록 N · @종류 타이틀 비교 · 하위 기록 N, 볼 수 있는 것만).
 * 기간: 1개월 · 3개월 · 6개월 · 1년 · 전체 · 직접(기간 달력). 고른 기간의 기록만 센다.
 * 맨 아래: 이 기간의 기록 목록(누르면 그 기록으로).
 */

private val Card = Color(0xFFFFFFFF)
private val CardLine = Color(0xFFEFEBE5)
private val Soft = Color(0xFFF7F5F1)
private val Muted = Color(0xFF8E8A84)
private val Up = Color(0xFF2F7D4F)
private val Down = Color(0xFFB4442F)
private val BarBlue = Color(0xFF8FB3CB)
private val RangeLine = Color(0xFFC9D6DF)

private fun isMoneyUnit(u: String) = u in setOf("원", "엔", "달러", "유로", "위안")
private fun num(d: Double, unit: String = ""): String =
    statNumber(if (unit == "원" || unit == "엔") Math.round(d).toDouble() else (d * 10).roundToInt() / 10.0) + unit
private fun ymd(ms: Long): String = fullDate(ms)
private fun md(ms: Long): String = fullDate(ms).drop(5)

@Composable
internal fun StatsScreen(
    graph: ConnectionGraph,
    block: GraphBlock,
    startScope: StatsScope,
    onOpen: (String) -> Unit,
    onClose: () -> Unit,
) {
    val scopes = remember(graph, block) { StatsPage.scopes(graph, block) }
    var scope by remember(block.id) { mutableStateOf(startScope.takeIf { it in scopes } ?: scopes.firstOrNull() ?: StatsScope.Same) }
    var period by remember(block.id) { mutableStateOf(StatsPeriod.All) }
    var custom by remember(block.id) { mutableStateOf<StatsRange?>(null) }
    var key by remember(block.id) { mutableStateOf<String?>(null) }
    val zone = ZoneId.systemDefault()
    val all = remember(graph, block, scope) { StatsPage.records(graph, block, scope) }
    val range = StatsPage.range(all, period, System.currentTimeMillis(), custom, zone)
    // 지역(2026-11-11): 타이틀 비교·하위 기록에서 시·도 → 구·군으로 거른다(장소 칸의 지역, 없으면 주소).
    var city by remember(block.id, scope) { mutableStateOf<String?>(null) }
    var district by remember(block.id, scope) { mutableStateOf<String?>(null) }
    val inPeriod = StatsPage.inRange(all, range)
    val cities = if (scope == StatsScope.Same) emptyList() else StatsPage.cities(inPeriod)
    if (city != null && cities.none { it.name == city }) { city = null; district = null }
    val recs = StatsPage.inRegion(inPeriod, city, district)
    val prev = if (period == StatsPeriod.All) emptyList() else StatsPage.inRegion(StatsPage.inRange(all, StatsPage.previous(range)), city, district)
    val col = GraphColors.keyword(block.keyword)

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Paper.bg)) {
            // 머리
            Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                    Icon(GraphIcons.Back, contentDescription = "뒤로", tint = Paper.ink, modifier = Modifier.size(20.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text("통계", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, fontFamily = SerifFamily)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(col))
                        val sub = when (scope) {
                            StatsScope.Same -> "  @${block.keyword} ${block.title}"
                            StatsScope.Kind -> "  @${block.keyword}의 타이틀 ${all.map { ConnectionGraph.normalize(it.title) }.toSet().size}개"
                            StatsScope.Children -> "  @${block.keyword} ${block.title} 아래 기록"
                        }
                        val where = listOfNotNull(city, district).joinToString(" ")
                        Text(if (where.isEmpty()) sub else "$sub · $where", color = Paper.sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFEAE8E5)))
            if (scopes.size > 1) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    scopes.forEach { s ->
                        val label = when (s) {
                            StatsScope.Same -> "같은 기록 ${graph.sameRecords(block).size}"
                            StatsScope.Kind -> "@${block.keyword} 타이틀 비교"
                            StatsScope.Children -> "하위 기록 ${StatsPage.descendants(graph, block).size}"
                        }
                        Pill(label, s == scope, dark = true) { scope = s; key = null }
                    }
                }
            }
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 14.dp, bottom = 28.dp)) {
                PeriodBar(period) { p ->
                    if (p == StatsPeriod.Custom && custom == null) custom = range
                    period = p
                }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Text("${ymd(range.from)} – ${ymd(range.to)}", color = Color(0xFF3C3A36), fontSize = 13.sp)
                    if (period == StatsPeriod.Custom) {
                        val text = "${ymd(range.from).replace('.', '/')}~${ymd(range.to).replace('.', '/')}"
                        DateButton(text, range = true) { picked ->
                            val a = picked.substringBefore('~')
                            val b = picked.substringAfter('~', a)
                            fun ms(d: String) = java.time.LocalDate.parse(d.replace('/', '-')).atStartOfDay(zone).toInstant().toEpochMilli()
                            runCatching { custom = StatsRange(ms(a), ms(b)) }
                        }
                    }
                }
                if (cities.isNotEmpty()) {
                    RegionBar(cities, city, district, if (city != null) StatsPage.districts(inPeriod, city!!) else emptyList(), inPeriod.size) { c, d -> city = c; district = d }
                }
                if (recs.isEmpty()) {
                    Text("이 기간에는 기록이 없어요", color = Muted, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                } else {
                    when (scope) {
                        StatsScope.Same -> SameBody(recs, prev, range, compare = period != StatsPeriod.All)
                        StatsScope.Kind -> KindBody(block, recs, key, { key = it }, onOpen)
                        StatsScope.Children -> ChildrenBody(recs, prev, range, onOpen)
                    }
                    Text("이 기간의 기록 ${recs.size}", color = Paper.sub, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp, start = 2.dp))
                    recs.asReversed().take(30).forEach { m -> RecordRow(m, m.id == block.id, scope, onOpen) }
                    if (recs.size > 30) Text("외 ${recs.size - 30}개", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(4.dp))
                }
            }
        }
    }
}

// ---------- 공통 조각 ----------

/**
 * 지역 칩(2026-11-11): "지역" · 전체 N · 서울 N · 부산 N … 시·도를 고르면 그 아래 줄에 구·군(둘 이상일 때).
 * 같은 칩을 다시 누르면 한 단계 위로. 지역이 없는 기록(장소를 고르지 않음)은 "전체"에만 들어간다.
 */
@Composable
private fun RegionBar(cities: List<StatsPage.RegionCount>, city: String?, district: String?, districts: List<StatsPage.RegionCount>, total: Int, onPick: (String?, String?) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("지역", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(end = 2.dp))
            Pill("전체 $total", city == null) { onPick(null, null) }
            cities.forEach { c -> Pill("${c.name} ${c.count}", city == c.name) { if (city == c.name) onPick(null, null) else onPick(c.name, null) } }
        }
        if (city != null && districts.size > 1) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 6.dp, start = 30.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                districts.forEach { d -> Pill("${d.name} ${d.count}", district == d.name) { onPick(city, if (district == d.name) null else d.name) } }
            }
        }
    }
}

@Composable
private fun Pill(text: String, on: Boolean, dark: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(999.dp)
    Text(
        text,
        color = if (on) (if (dark) Color.White else Paper.accentInk) else Color(0xFF3C3A36),
        fontSize = 12.5.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.clip(shape)
            .background(if (on) (if (dark) Paper.ink else Color(0xFFEEF4F8)) else Card)
            .border(1.dp, if (on) (if (dark) Paper.ink else Paper.accentInk) else Color(0xFFE3E0DB), shape)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
private fun PeriodBar(period: StatsPeriod, onPick: (StatsPeriod) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper.chip).padding(3.dp)) {
        StatsPeriod.entries.forEach { p ->
            val on = p == period
            Box(
                Modifier.weight(1f).then(if (on) Modifier.shadow(1.dp, RoundedCornerShape(9.dp)) else Modifier).clip(RoundedCornerShape(9.dp))
                    .background(if (on) Card else Color.Transparent).clickable { onPick(p) }.padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) { Text(p.label, color = if (on) Paper.ink else Paper.sub, fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1) }
        }
    }
}

@Composable
private fun StatCard(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(16.dp)).background(Card).border(1.dp, CardLine, RoundedCornerShape(16.dp)).padding(14.dp)) { content() }
}

@Composable
private fun CardHead(title: String, right: String = "", rightColor: Color = Paper.sub, dot: Color? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (dot != null) { Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(dot)); Spacer(Modifier.width(6.dp)) }
        Text(title, color = Paper.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (right.isNotEmpty()) Text(right, color = rightColor, fontSize = 12.sp)
    }
}

/** 요약 칸(2~3칸). */
@Composable
private fun Tiles(vararg tiles: Triple<String, Pair<String, String>, Pair<String, Color>>) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.forEach { (label, value, foot) ->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Card).border(1.dp, CardLine, RoundedCornerShape(14.dp)).padding(12.dp)) {
                Text(label, color = Muted, fontSize = 11.sp)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(value.first, color = Paper.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(value.second, color = Paper.sub, fontSize = 12.sp, modifier = Modifier.padding(start = 2.dp, bottom = 2.dp))
                }
                Text(foot.first, color = foot.second, fontSize = 11.sp, maxLines = 1)
            }
        }
    }
}

/** 칸 안의 작은 숫자 묶음(2~4칸). */
@Composable
private fun Mini(items: List<Triple<String, String, Color>>, columns: Int = items.size) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(RoundedCornerShape(10.dp)).background(Soft).padding(horizontal = 10.dp, vertical = 8.dp)) {
        items.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { (l, v, c) ->
                    Column(Modifier.weight(1f).padding(vertical = 2.dp)) {
                        Text(l, color = Muted, fontSize = 10.5.sp)
                        Text(v, color = c, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Big(label: String, value: String, unit: String, size: Int = 32) {
    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 6.dp)) {
        Text(label, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(end = 6.dp, bottom = 5.dp))
        Text(value, color = Paper.ink, fontSize = size.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(unit, color = Paper.sub, fontSize = 14.sp, modifier = Modifier.padding(start = 3.dp, bottom = 5.dp))
    }
}

private fun delta(d: Double, unit: String): Pair<String, Color> = when {
    d > 0 -> "▲ ${num(d, unit)}" to Up
    d < 0 -> "▼ ${num(abs(d), unit)}" to Down
    else -> "0$unit" to Paper.ink
}

@Composable
private fun RecordRow(m: GraphBlock, current: Boolean, scope: StatsScope, onOpen: (String) -> Unit) {
    val money = StatsPage.money(m).groupBy { it.unit }.map { (u, l) -> num(l.sumOf { it.amount }, u) }.joinToString(" · ")
    Row(
        Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(12.dp)).background(Card)
            .border(1.dp, if (current) Paper.accentInk else CardLine, RoundedCornerShape(12.dp)).clickable { onOpen(m.id) }.padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(ymd(m.createdAt), color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(88.dp))
        val body = if (scope == StatsScope.Same) m.fields.joinToString(" · ") { "${it.key} ${it.text}" }.ifEmpty { "항목 없음" } else "${m.title} · @${m.keyword}"
        Text(body, color = Color(0xFF5C5953), fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (scope != StatsScope.Same && money.isNotEmpty()) Text("  $money", color = Paper.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        if (current) Text("  지금", color = Paper.accentInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

// ---------- 같은 기록 ----------

@Composable
private fun SameBody(recs: List<GraphBlock>, prev: List<GraphBlock>, range: StatsRange, compare: Boolean) {
    val s = RecordStats.of(recs, minCount = 1) ?: return
    val ps = RecordStats.of(prev, minCount = 1)
    val dc = recs.size - prev.size
    Tiles(
        Triple("기록", "${s.count}" to "번", if (!compare) "고른 기간" to Muted else "이전 기간보다 ${if (dc > 0) "+" else ""}$dc" to (if (dc > 0) Up else if (dc < 0) Down else Muted)),
        Triple("평균 간격", (s.everyDays?.roundToInt()?.toString() ?: "–") to (if (s.everyDays != null) "일" else ""), "마지막 ${md(s.last)}" to Muted),
        Triple("항목", "${s.fields.size}" to "개", "숫자 ${s.fields.count { it is FieldStat.Numeric }}개" to Muted),
    )
    // 숫자 항목(꺾은선)을 먼저.
    s.fields.sortedBy { if (it is FieldStat.Numeric) 0 else 1 }.forEach { f ->
        when (f) {
            is FieldStat.Numeric -> StatCard {
                val pf = ps?.fields?.firstOrNull { it is FieldStat.Numeric && it.key == f.key && it.unit == f.unit } as? FieldStat.Numeric
                val vs = pf?.let { f.average - it.average }
                if (vs != null && abs(vs) > 1e-9) CardHead(f.key, "이전 기간 평균보다 ${if (vs > 0) "▲" else "▼"} ${num(abs(vs), f.unit)}", if (vs > 0) Up else Down)
                else CardHead(f.key, "${f.points.size}번 기록")
                // 가격처럼 더하는 값(통화, 또는 이름이 가격·금액·비용…인 숫자)은 평균 옆에 합계도 크게(2026-11-12).
                val summable = f.kind == "money" || isPriceKey(f.key)
                if (summable) Row(Modifier.fillMaxWidth()) {
                    Box(Modifier.weight(1f)) { Big("평균", num(f.average), f.unit, size = 24) }
                    Box(Modifier.weight(1f)) { Big("합계", num(f.total), f.unit, size = 24) }
                } else Big("평균", num(f.average), f.unit)
                val ch = delta(f.change, f.unit)
                Mini(
                    if (summable) listOf(
                        Triple("최고", num(f.max, f.unit), Paper.ink), Triple("최저", num(f.min, f.unit), Paper.ink),
                        Triple("처음 → 마지막", ch.first, ch.second), Triple("기록", "${f.points.size}번", Paper.ink),
                    ) else listOf(
                        Triple("최고", num(f.max, f.unit), Paper.ink), Triple("최저", num(f.min, f.unit), Paper.ink),
                        Triple("처음 → 마지막", ch.first, ch.second), Triple("기록", "${f.points.size}번", Paper.ink),
                    ),
                )
                if (f.points.size >= 2) LineChart(f, range)
            }
            is FieldStat.Frequent -> StatCard {
                CardHead(f.key, "자주 나온 값")
                Spacer(Modifier.height(8.dp))
                Bars(f.top.map { Triple(it.first, it.second.toDouble(), "${it.second}번") })
            }
        }
    }
}

/** 시간 비례 꺾은선: x는 실제 날짜, 평균 점선, 최고·최저·마지막 값 표시, 아래에 기간 양 끝 날짜. */
@Composable
private fun LineChart(f: FieldStat.Numeric, range: StatsRange) {
    val measurer = rememberTextMeasurer()
    val ink = Paper.accentInk
    Canvas(Modifier.fillMaxWidth().height(128.dp).padding(top = 4.dp)) {
        val pl = 8.dp.toPx(); val pr = 8.dp.toPx(); val top = 18.dp.toPx(); val bot = 24.dp.toPx()
        val span = (range.to - range.from).coerceAtLeast(1L).toFloat()
        val lo = f.min; val hi = f.max; val rg = (hi - lo).takeIf { it > 0 } ?: maxOf(1.0, abs(hi) * 0.1)
        fun x(t: Long) = pl + (size.width - pl - pr) * ((t - range.from) / span)
        fun y(v: Double) = top + (size.height - top - bot) * (1f - ((v - (lo - rg * 0.2)) / (rg * 1.4)).toFloat())
        val base = size.height - bot
        for (k in 0..2) drawLine(Color(0xFFF1EFEB), Offset(pl, top + (base - top) * k / 2), Offset(size.width - pr, top + (base - top) * k / 2), 1f)
        drawLine(Color(0xFFE3E0DB), Offset(pl, base), Offset(size.width - pr, base), 1f)
        val ya = y(f.average)
        drawLine(Color(0xFFB9B4AC), Offset(pl, ya), Offset(size.width - pr, ya), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f)))
        val small = TextStyle(color = Muted, fontSize = 9.5.sp)
        measurer.measure("평균", small).let { drawText(it, topLeft = Offset(size.width - pr - it.size.width, ya - it.size.height - 2)) }
        val pts = f.points.map { (t, v) -> Offset(x(t), y(v)) }
        if (pts.size > 1) {
            val line = Path().apply { pts.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
            val area = Path().apply { addPath(line); lineTo(pts.last().x, base); lineTo(pts.first().x, base); close() }
            drawPath(area, Brush.verticalGradient(listOf(Color(0xFFCDE3EF).copy(alpha = 0.7f), Color(0xFFCDE3EF).copy(alpha = 0f)), startY = top, endY = base))
            drawPath(line, ink, style = Stroke(width = 2.dp.toPx(), join = androidx.compose.ui.graphics.StrokeJoin.Round, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        }
        val iMax = f.points.indexOfFirst { it.second == f.max }
        val iMin = f.points.indexOfFirst { it.second == f.min }
        val label = TextStyle(color = Paper.ink, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
        pts.forEachIndexed { i, p ->
            val last = i == pts.lastIndex
            if (last) drawCircle(ink, 5.dp.toPx(), p) else { drawCircle(Color.White, 4.dp.toPx(), p); drawCircle(ink, 4.dp.toPx(), p, style = Stroke(2.dp.toPx())) }
            if (i == iMax || i == iMin || last || pts.size <= 5) {
                val m = measurer.measure(statNumber(f.points[i].second), if (last) label.copy(fontWeight = FontWeight.Bold) else label)
                drawText(m, topLeft = Offset(p.x - m.size.width / 2f, p.y - m.size.height - 6.dp.toPx()))
            }
        }
        val axis = TextStyle(color = Muted, fontSize = 10.sp)
        measurer.measure(ymd(range.from), axis).let { drawText(it, topLeft = Offset(pl, size.height - it.size.height)) }
        measurer.measure(ymd(range.to), axis).let { drawText(it, topLeft = Offset(size.width - pr - it.size.width, size.height - it.size.height)) }
    }
}

/** 가로 막대(0부터). (이름, 값, 오른쪽 글). */
@Composable
private fun Bars(rows: List<Triple<String, Double, String>>, color: Color = BarBlue) {
    val most = rows.maxOfOrNull { it.second }?.takeIf { it > 0 } ?: 1.0
    rows.forEach { (name, v, right) ->
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(name, color = Paper.ink, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(96.dp))
            Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFFF1EFEB))) {
                Box(Modifier.fillMaxWidth((v / most).toFloat().coerceIn(0f, 1f)).height(10.dp).clip(RoundedCornerShape(5.dp)).background(color))
            }
            Text(right, color = Paper.sub, fontSize = 12.sp, modifier = Modifier.width(44.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
    }
}

// ---------- 하위 기록 ----------

@Composable
private fun ChildrenBody(recs: List<GraphBlock>, prev: List<GraphBlock>, range: StatsRange, onOpen: (String) -> Unit) {
    val s = remember(recs) { StatsPage.spend(recs) }
    val u = s.unit
    val pSum = prev.sumOf { b -> StatsPage.money(b).filter { it.code == s.code }.sumOf { it.amount } }
    // 점수 같은 숫자 항목이 있으면 하위 기록 안 순위(2026-11-11: "맛집 · 서울" 아래 맛집들을 평점순으로).
    ScoreRanking(recs, onOpen)
    if (s.total <= 0.0 && s.others.isEmpty()) {
        // 돈 항목이 없으면 쓴 돈 대신 종류별 개수만.
        StatCard {
            CardHead("종류별", "하위 기록 ${recs.size}개")
            Spacer(Modifier.height(6.dp))
            Bars(s.byKeyword.map { Triple(it.keyword, it.count.toDouble(), "${it.count}개") })
        }
        return
    }
    StatCard {
        Text("쓴 돈 · 하위 기록 ${recs.size}개", color = Paper.sub, fontSize = 12.sp)
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(vertical = 4.dp)) {
            Text(num(s.total), color = Paper.ink, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            Text(u, color = Paper.sub, fontSize = 15.sp, modifier = Modifier.padding(start = 3.dp, bottom = 6.dp))
        }
        val foot = buildList {
            add("하루 평균 ${num(s.total / range.days, u)}")
            add("${range.days}일")
            if (prev.isNotEmpty() && pSum > 0) add("이전 기간 ${num(pSum, u)}")
        }.joinToString(" · ")
        Text(foot, color = Color(0xFF5C5953), fontSize = 12.5.sp)
        if (s.others.isNotEmpty()) Text(s.others.joinToString(" · ") { num(it.amount, it.unit) } + " 따로", color = Color(0xFF5C5953), fontSize = 12.5.sp, modifier = Modifier.padding(top = 2.dp))
        // 종류별 비율 띠(2px 틈) + 범례
        if (s.total > 0) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 10.dp).height(14.dp).clip(RoundedCornerShape(7.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                s.byKeyword.filter { it.total > 0 }.forEach { k ->
                    Box(Modifier.weight((k.total / s.total).toFloat().coerceAtLeast(0.004f)).fillMaxSize().background(GraphColors.keyword(k.keyword)))
                }
            }
        } else Spacer(Modifier.height(10.dp))
        s.byKeyword.forEach { k ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(GraphColors.keyword(k.keyword)))
                Text("  ${k.keyword}", color = Paper.ink, fontSize = 13.sp)
                Text(" ${k.count}개", color = Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text(num(k.total, u), color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(if (s.total > 0) "${(k.total / s.total * 100).roundToInt()}%" else "", color = Muted, fontSize = 11.5.sp, modifier = Modifier.width(40.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
        }
    }
    if (s.byDay.size in 2..31) StatCard {
        CardHead("날짜별", "하루에 쓴 돈")
        DayBars(s, u)
    }
    s.byKeyword.forEach { k ->
        StatCard {
            CardHead(k.keyword, num(k.total, u), dot = GraphColors.keyword(k.keyword))
            val items = buildList {
                add(Triple("${k.count}개 평균", num(k.average, u), Paper.ink))
                if (k.nights > 0) add(Triple("1박당", num(k.total / k.nights, u), Paper.ink))
                if (k.people > 0) add(Triple("1인당", num(k.total / k.people, u), Paper.ink))
                add(Triple("가장 큰 지출", num(k.largest, u), Paper.ink))
                k.topMenu?.let { add(Triple("많이 먹은 메뉴", "${it.first} ${it.second}번", Paper.ink)) }
            }.take(4)
            Mini(items, columns = 2)
        }
    }
    if (s.places.isNotEmpty()) StatCard {
        CardHead("장소", "돈을 많이 쓴 곳")
        Spacer(Modifier.height(6.dp))
        val top = s.places.take(5)
        val most = top.first().total.takeIf { it > 0 } ?: 1.0
        top.forEachIndexed { i, p ->
            RankRow(i + 1, p.name + if (p.count > 1) "  ${p.count}번" else "", num(p.total, u), (p.total / most).toFloat(), { onOpen(p.latestId) })
        }
    }
}

/** 하위 기록 안 숫자 항목(통화 제외) 순위: 타이틀별 평균, 높은 순 10위(2026-11-11). 항목이 여럿이면 칩으로 고른다. */
@Composable
private fun ScoreRanking(recs: List<GraphBlock>, onOpen: (String) -> Unit) {
    val keys = remember(recs) { StatsPage.numericKeys(recs).filter { it.kind != "money" } }
    if (keys.isEmpty()) return
    var pick by remember(recs) { mutableStateOf(keys.first()) }
    val k = keys.firstOrNull { it == pick } ?: keys.first()
    val rows = StatsPage.compare(recs, k)
    if (rows.isEmpty()) return
    StatCard {
        CardHead("${k.key} 높은 순", "${rows.size}곳 · 평균")
        if (keys.size > 1) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                keys.forEach { x -> Pill(x.key, x == k) { pick = x } }
            }
        }
        Spacer(Modifier.height(4.dp))
        val most = rows.first().average.takeIf { it > 0 } ?: 1.0
        rows.take(10).forEachIndexed { i, r ->
            RankRow(i + 1, r.title + if (r.count > 1) "  ${r.count}번" else "", num(r.average, k.unit), (r.average / most).toFloat(), { onOpen(r.latestId) })
        }
        if (rows.size > 10) Text("외 ${rows.size - 10}개", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun DayBars(s: StatsPage.Spend, u: String) {
    val measurer = rememberTextMeasurer()
    val days = s.byDay
    val order = s.byKeyword.map { it.keyword }
    val colors = order.associateWith { GraphColors.keyword(it) }
    Canvas(Modifier.fillMaxWidth().height(150.dp).padding(top = 8.dp)) {
        val bot = 22.dp.toPx(); val top = 18.dp.toPx()
        val most = days.maxOf { it.total }.takeIf { it > 0 } ?: 1.0
        val slot = size.width / days.size
        val bw = minOf(36.dp.toPx(), slot - 8.dp.toPx())
        val base = size.height - bot
        days.forEachIndexed { i, d ->
            val x = slot * i + (slot - bw) / 2
            var y = base
            order.forEach { kw ->
                val v = d.byKeyword[kw] ?: 0.0
                if (v <= 0) return@forEach
                val h = ((base - top) * (v / most)).toFloat()
                // 쌓인 칸 사이 2px 틈
                drawRoundRect(colors.getValue(kw), Offset(x, y - h + 1f), Size(bw, (h - 2f).coerceAtLeast(1f)), CornerRadius(3.dp.toPx()))
                y -= h
            }
            val t = d.total
            val label = if (t >= 10_000) statNumber((t / 1000).roundToInt() / 10.0) + "만" else statNumber(t)
            measurer.measure(label, TextStyle(color = Paper.ink, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)).let { drawText(it, topLeft = Offset(x + bw / 2 - it.size.width / 2, y - it.size.height - 3.dp.toPx())) }
            measurer.measure("%02d.%02d".format(d.day.monthValue, d.day.dayOfMonth), TextStyle(color = Muted, fontSize = 10.sp)).let { drawText(it, topLeft = Offset(x + bw / 2 - it.size.width / 2, size.height - it.size.height)) }
        }
        drawLine(Color(0xFFE3E0DB), Offset(0f, base), Offset(size.width, base), 1f)
    }
}

@Composable
private fun RankRow(rank: Int, name: String, value: String, frac: Float, onClick: () -> Unit, highlight: Boolean = false) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$rank", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(22.dp))
            Text(name, color = if (highlight) Paper.accentInk else Paper.ink, fontSize = 13.sp, fontWeight = if (highlight) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(value, color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Box(Modifier.padding(start = 22.dp, top = 4.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFFF1EFEB))) {
            Box(Modifier.fillMaxWidth(frac.coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(3.dp)).background(if (highlight) Paper.accentInk else BarBlue))
        }
    }
}

// ---------- 타이틀 비교 ----------

private val Medal = listOf(Color(0xFFF6E7B8) to Color(0xFF7A5B12), Color(0xFFE4E7EC) to Color(0xFF4B5563), Color(0xFFF1DCCB) to Color(0xFF7C4A25))

@Composable
private fun KindBody(block: GraphBlock, recs: List<GraphBlock>, key: String?, onKey: (String) -> Unit, onOpen: (String) -> Unit) {
    val ranking = remember(recs) { StatsPage.titleRanking(recs) }
    val me = ConnectionGraph.normalize(block.title)
    Tiles(
        Triple("타이틀", "${ranking.size}" to "개", "@${block.keyword}" to Muted),
        Triple("기록", "${recs.size}" to "번", "고른 기간" to Muted),
    )
    // 많이 기록한 타이틀 1~3위(2026-11-11).
    StatCard {
        val top = ranking.take(3)
        CardHead("많이 기록한 타이틀", "TOP ${top.size}")
        Spacer(Modifier.height(4.dp))
        top.forEachIndexed { i, t ->
            val mine = ConnectionGraph.normalize(t.title) == me
            Column(Modifier.fillMaxWidth().clickable { onOpen(t.latestId) }.padding(vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(24.dp).clip(CircleShape).background(Medal[i].first), contentAlignment = Alignment.Center) {
                        Text("${i + 1}", color = Medal[i].second, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(t.title, color = if (mine) Paper.accentInk else Paper.ink, fontSize = 14.sp, fontWeight = if (mine) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 10.dp))
                    Text("${t.count}", color = Paper.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("번", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(start = 2.dp))
                }
                Box(Modifier.padding(start = 34.dp, top = 6.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFFF1EFEB))) {
                    Box(Modifier.fillMaxWidth(t.count / top.first().count.toFloat()).height(6.dp).clip(RoundedCornerShape(3.dp)).background(BarBlue))
                }
            }
        }
    }
    val keys = remember(recs) { StatsPage.numericKeys(recs) }
    if (keys.isEmpty()) {
        Text("비교할 숫자 항목이 없어요", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 12.dp))
        return
    }
    val k = keys.firstOrNull { it.key + it.unit == key } ?: keys.first()
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        keys.forEach { x -> Pill(if (keys.count { it.key == x.key } > 1) "${x.key} (${x.unit})" else x.key, x == k) { onKey(x.key + x.unit) } }
    }
    val rows = StatsPage.compare(recs, k)
    if (rows.isEmpty()) return
    // 평균은 0부터 막대로 그리면 차이가 안 보여서, 같은 눈금 위에 범위(최저~최고) 선과 평균 점, 전체 평균 점선으로 그린다.
    val lo = rows.minOf { it.min }; val hi = rows.maxOf { it.max }; val pad = ((hi - lo).takeIf { it > 0 } ?: 1.0) * 0.08
    fun pos(v: Double) = ((v - (lo - pad)) / ((hi - lo) + 2 * pad)).toFloat()
    val allAvg = rows.sumOf { it.average * it.count } / rows.sumOf { it.count }
    StatCard {
        CardHead("${k.key} 평균 · 높은 순", "전체 평균 ${num(allAvg, k.unit)}")
        Spacer(Modifier.height(4.dp))
        rows.take(12).forEachIndexed { i, r ->
            val mine = ConnectionGraph.normalize(r.title) == me
            Column(Modifier.fillMaxWidth().clickable { onOpen(r.latestId) }.padding(vertical = 7.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(22.dp))
                    Text(r.title, color = if (mine) Paper.accentInk else Paper.ink, fontSize = 13.sp, fontWeight = if (mine) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("  ${r.count}번" + if (r.count > 1) " · ${statNumber(r.min)}~${statNumber(r.max)}" else "", color = Muted, fontSize = 11.sp, maxLines = 1, modifier = Modifier.weight(1f))
                    Text(num(r.average, k.unit), color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                val dot = if (mine) Paper.accentInk else Color(0xFF5C86A3)
                Canvas(Modifier.padding(start = 22.dp, top = 4.dp).fillMaxWidth().height(12.dp)) {
                    val cy = size.height / 2
                    drawLine(RangeLine, Offset(size.width * pos(r.min), cy), Offset(size.width * pos(r.max), cy), 2.dp.toPx())
                    val ax = size.width * pos(allAvg)
                    drawLine(Color(0xFFB9B4AC), Offset(ax, 0f), Offset(ax, size.height), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 3f)))
                    val c = Offset(size.width * pos(r.average), cy)
                    if (mine) drawCircle(dot, 5.dp.toPx(), c) else { drawCircle(Color.White, 5.dp.toPx(), c); drawCircle(dot, 5.dp.toPx(), c, style = Stroke(2.dp.toPx())) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text(num(lo, k.unit), color = Muted, fontSize = 10.5.sp)
            Text("점선 = 전체 평균 · 선 = 최저~최고", color = Muted, fontSize = 10.5.sp, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Text(num(hi, k.unit), color = Muted, fontSize = 10.5.sp)
        }
        if (rows.size > 12) Text("외 ${rows.size - 12}개", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
    }
    if (isMoneyUnit(k.unit) || isPriceKey(k.key)) StatCard {
        CardHead("${k.key} 합계", num(rows.sumOf { it.total }, k.unit))
        Spacer(Modifier.height(4.dp))
        val bySum = rows.sortedByDescending { it.total }.take(5)
        val most = bySum.first().total.takeIf { it > 0 } ?: 1.0
        bySum.forEachIndexed { i, r -> RankRow(i + 1, r.title, num(r.total, k.unit), (r.total / most).toFloat(), { onOpen(r.latestId) }, ConnectionGraph.normalize(r.title) == me) }
    }
}

/** 이름이 가격 같은 숫자 항목(통화 자료형이 아니어도 합계를 보여 준다, 2026-11-12). */
internal fun isPriceKey(key: String): Boolean {
    val k = key.replace(" ", "")
    return listOf("가격", "금액", "비용", "요금", "값", "가격(원)", "지출", "결제").any { k.contains(it) } || k.endsWith("비") || k.endsWith("료")
}
