package com.arch.sns.feature.graph

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.graph.Bohr
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.SearchGroup
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** 찾기 화면의 지금 단계. */
data class SearchView(val center: String, val centerKeyword: String?, val groups: List<SearchGroup>, val blocks: List<GraphBlock>)

fun searchViewOf(graph: ConnectionGraph, q: SearchState): SearchView? {
    if (q.query.isBlank()) return null
    val hits = graph.search(q.query)
    return when {
        q.keyword == null -> SearchView(q.query, null, ConnectionGraph.groupByKeyword(hits), emptyList())
        q.place == null -> SearchView("@${q.keyword}", q.keyword, ConnectionGraph.groupByPlace(hits, q.keyword), emptyList())
        else -> SearchView(
            q.place,
            q.keyword,
            emptyList(),
            ConnectionGraph.groupByPlace(hits, q.keyword).firstOrNull { it.name == q.place }?.blocks.orEmpty(),
        )
    }
}

/**
 * 찾기 묶음(명세 "검색으로 묶기", 보기 전용). 검색어(또는 고른 묶음)가 흐린 가운데,
 * 둘레에 묶음, 마지막 단계에서는 블록들이 보어 껍질로. 묶음을 누르면 [onGroup], 블록을 누르면 [onBlock].
 */
@Composable
fun SearchCanvas(
    view: SearchView,
    graph: ConnectionGraph,
    flowT: State<Float>,
    motion: Boolean,
    topPad: Float,
    onGroup: (String) -> Unit,
    onBlock: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val label = TextStyle(color = GraphColors.label, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    val small = TextStyle(color = GraphColors.label.copy(alpha = 0.9f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
    val centerStyle = TextStyle(color = Color(0xFFF4F6FB), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    val group by rememberUpdatedState(onGroup)
    val block by rememberUpdatedState(onBlock)

    fun place(w: Float, h: Float, density: Float): Pair<Offset, Float> {
        val c = Offset(w / 2, topPad + (h - topPad) / 2)
        return c to min(w, h - topPad) * 0.32f
    }

    fun blockSpots(c: Offset, w: Float, h: Float, density: Float): List<Offset> {
        val list = view.blocks
        var maxN = 1
        var used = 0
        while (used + Bohr.capacity(maxN) < list.size) { used += Bohr.capacity(maxN); maxN++ }
        val step = min(46f * density, min(w, h - topPad) * 0.44f / maxN)
        var n = 1
        var u = 0
        return list.indices.map { i ->
            while (u + Bohr.capacity(n) <= i) { u += Bohr.capacity(n); n++ }
            val inShell = min(Bohr.capacity(n), list.size - u)
            val a = -PI.toFloat() / 2 + n * 0.9f + 2 * PI.toFloat() * (i - u) / inShell
            Offset(c.x + cos(a) * step * n, c.y + sin(a) * step * n)
        }
    }

    /**
     * 묶음 자리(2026-11-11, 뭉친다는 의견으로 다시 짬). 한 원에 다 늘어놓지 않고 개수에 따라 껍질 1~3개(타원, 화면 비율대로)에
     * 큰 묶음부터 안쪽에 놓고, 껍질마다 각도를 엇갈린다. 그다음 원과 이름표가 겹치지 않게 몇 번 밀어 내고 화면 안에 가둔다.
     * 반환: 자리와 원 반지름(px).
     */
    fun groupSpots(w: Float, h: Float, density: Float): List<Pair<Offset, Float>> {
        val gs = view.groups
        if (gs.isEmpty()) return emptyList()
        val n = gs.size
        val top = topPad
        val c = Offset(w / 2, top + (h - top) / 2)
        val rx = w * 0.40f
        val ry = (h - top) * 0.36f
        val shells = when { n <= 6 -> 1; n <= 14 -> 2; else -> 3 }
        // 껍질 둘레에 비례해 나눈다(안쪽이 적게).
        val scales = (1..shells).map { 0.42f + 0.58f * it / shells }
        val weights = scales.map { it }
        val total = weights.sum()
        val counts = weights.map { (n * it / total).toInt().coerceAtLeast(1) }.toMutableList()
        while (counts.sum() > n) counts[counts.indexOfLast { it > 1 }]--
        while (counts.sum() < n) counts[counts.size - 1]++
        val maxN = gs.maxOf { it.blocks.size }.toFloat()
        // 원 크기: 개수가 많으면 작게(겹침 방지).
        val big = (if (n <= 6) 30f else if (n <= 14) 22f else 16f) * density
        val small = 9f * density
        val spots = mutableListOf<Pair<Offset, Float>>()
        var i = 0
        counts.forEachIndexed { k, cnt ->
            val sc = scales[k]
            val off = k * 0.6f
            for (j in 0 until cnt) {
                val a = -PI.toFloat() / 2 + off + 2 * PI.toFloat() * j / cnt
                val r = small + (big - small) * sqrt(gs[i].blocks.size / maxN)
                spots += Offset(c.x + cos(a) * rx * sc, c.y + sin(a) * ry * sc) to r
                i++
            }
        }
        // 밀어 내기: 원(빛 포함)과 아래 이름표를 한 덩어리로 보고 겹치면 서로 민다.
        val pos = spots.map { it.first }.toMutableList()
        val rad = spots.map { it.second * 1.25f + 14f * density }
        val minX = 28f * density; val maxX = w - 28f * density
        val minY = top + 24f * density; val maxY = h - 40f * density
        repeat(80) {
            for (a in pos.indices) for (b in a + 1 until pos.size) {
                val dx = pos[b].x - pos[a].x
                val dy = pos[b].y - pos[a].y
                val d = hypot(dx, dy).coerceAtLeast(0.01f)
                val need = rad[a] + rad[b]
                if (d < need) {
                    val push = (need - d) / 2f
                    val ux = dx / d; val uy = dy / d
                    pos[a] = Offset(pos[a].x - ux * push, pos[a].y - uy * push)
                    pos[b] = Offset(pos[b].x + ux * push, pos[b].y + uy * push)
                }
            }
            // 가운데 검색어 자리는 비워 둔다.
            for (a in pos.indices) {
                val dx = pos[a].x - c.x; val dy = pos[a].y - c.y
                val d = hypot(dx, dy).coerceAtLeast(0.01f)
                val need = rad[a] + 40f * density
                if (d < need) pos[a] = Offset(c.x + dx / d * need, c.y + dy / d * need)
                pos[a] = Offset(pos[a].x.coerceIn(minX, maxX), pos[a].y.coerceIn(minY, maxY))
            }
        }
        return pos.mapIndexed { k, o -> o to spots[k].second }
    }

    Canvas(
        modifier.pointerInput(view) {
            detectTapGestures { p ->
                val w = size.width.toFloat()
                val h = size.height.toFloat()
                val (c, _) = place(w, h, density)
                if (view.groups.isNotEmpty()) {
                    val spots = groupSpots(w, h, density)
                    val best = spots.indices.minByOrNull { hypot(spots[it].first.x - p.x, spots[it].first.y - p.y) }
                    if (best != null && hypot(spots[best].first.x - p.x, spots[best].first.y - p.y) < maxOf(30 * density, spots[best].second * 1.4f)) {
                        group(view.groups[best].name); return@detectTapGestures
                    }
                } else {
                    blockSpots(c, w, h, density).forEachIndexed { i, o ->
                        if (hypot(o.x - p.x, o.y - p.y) < 22 * density) { block(view.blocks[i].id); return@detectTapGestures }
                    }
                }
            }
        },
    ) {
        val w = size.width
        val h = size.height
        drawRect(Color(0xFF0B1020))
        val (c, ring) = place(w, h, density)
        val cc = view.centerKeyword?.let { GraphColors.keyword(it) } ?: GraphColors.label
        drawCircle(Brush.radialGradient(listOf(cc.copy(alpha = 0.16f), cc.copy(alpha = 0f)), center = c, radius = ring * 1.15f), ring * 1.15f, c)
        if (view.groups.isNotEmpty()) {
            val spots = groupSpots(w, h, density)
            spots.forEach { (o, _) -> drawLine(GraphColors.edge.copy(alpha = 0.12f), c, o, strokeWidth = 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 8f))) }
            view.groups.forEachIndexed { i, g ->
                val (o, r) = spots[i]
                val kw = view.centerKeyword ?: g.name.removePrefix("@")
                val gc = GraphColors.keyword(kw)
                drawCircle(Brush.radialGradient(listOf(gc.copy(alpha = 0.5f), gc.copy(alpha = 0.16f), gc.copy(alpha = 0f)), center = o, radius = r * 1.25f), r * 1.25f, o)
                val dots = min(g.blocks.size, 14)
                for (k in 0 until dots) {
                    val aa = k * 2.4f + (if (motion) flowT.value * 0.15f else 0f)
                    val rr = r * 0.7f * sqrt((k + 0.5f) / dots)
                    drawCircle(gc, 1.6f * density, Offset(o.x + cos(aa) * rr, o.y + sin(aa) * rr))
                }
                // 이름표: 이름은 10자까지(넘치면 …), 개수는 흐리게 따로.
                val name = if (g.name.length > 10) g.name.take(9) + "…" else g.name
                val m = measurer.measure(name, label)
                val cnt = measurer.measure(" ${g.blocks.size}", small)
                val tw = m.size.width + cnt.size.width
                val ty = o.y + r * 1.25f + 2 * density
                drawText(m, topLeft = Offset(o.x - tw / 2f, ty))
                drawText(cnt, topLeft = Offset(o.x - tw / 2f + m.size.width, ty + (m.size.height - cnt.size.height) / 2f))
            }
        } else if (view.blocks.isNotEmpty()) {
            val spots = blockSpots(c, w, h, density)
            val ids = view.blocks.map { it.id }.toSet()
            // 결과끼리 이미 맺은 상위·링크만 곡선으로
            view.blocks.forEach { b ->
                val to = spots[view.blocks.indexOf(b)]
                graph.parentOf(b)?.takeIf { it.id in ids }?.let { p -> curve(spots[view.blocks.indexOf(p)], to, 0.16f, false, GraphColors.keyword(p.keyword), flowT.value, 1, motion, 0.35f) }
                graph.linkTargets(b).filter { it.first.id in ids }.forEach { (t, _) -> curve(spots[view.blocks.indexOf(t)], to, -0.25f, false, GraphColors.keyword(t.keyword), flowT.value, 2, motion, 0.35f) }
            }
            view.blocks.forEachIndexed { i, b ->
                val o = spots[i]
                val r = (2.5f + min(graph.linkCount(b), 8) * 0.5f) * density
                drawCircle(GraphColors.keyword(b.keyword), r, o)
                if (view.blocks.size <= 20 || i < 10) {
                    val m = measurer.measure(b.title.take(18), small)
                    drawText(m, topLeft = Offset(o.x - m.size.width / 2f, o.y + r + 3 * density))
                }
            }
        }
        drawCircle(cc, 4 * density, c)
        val m = measurer.measure(view.center, centerStyle)
        drawText(m, topLeft = Offset(c.x - m.size.width / 2f, c.y - m.size.height - 8 * density))
    }
}
