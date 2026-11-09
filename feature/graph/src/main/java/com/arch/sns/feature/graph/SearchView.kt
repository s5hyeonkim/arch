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

    Canvas(
        modifier.pointerInput(view) {
            detectTapGestures { p ->
                val w = size.width.toFloat()
                val h = size.height.toFloat()
                val (c, ring) = place(w, h, density)
                if (view.groups.isNotEmpty()) {
                    view.groups.forEachIndexed { i, g ->
                        val a = -PI.toFloat() / 2 + 2 * PI.toFloat() * i / view.groups.size
                        val o = Offset(c.x + cos(a) * ring, c.y + sin(a) * ring)
                        if (hypot(o.x - p.x, o.y - p.y) < 40 * density) { group(g.name); return@detectTapGestures }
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
            val maxN = view.groups.maxOf { it.blocks.size }.toFloat()
            view.groups.forEachIndexed { i, g ->
                val a = -PI.toFloat() / 2 + 2 * PI.toFloat() * i / view.groups.size
                val o = Offset(c.x + cos(a) * ring, c.y + sin(a) * ring)
                val kw = view.centerKeyword ?: g.name.removePrefix("@")
                val gc = GraphColors.keyword(kw)
                val r = (12f + 22f * sqrt(g.blocks.size / maxN)) * density
                drawLine(GraphColors.edge.copy(alpha = 0.14f), c, o, strokeWidth = 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 8f)))
                drawCircle(Brush.radialGradient(listOf(gc.copy(alpha = 0.55f), gc.copy(alpha = 0.18f), gc.copy(alpha = 0f)), center = o, radius = r * 1.6f), r * 1.6f, o)
                val dots = min(g.blocks.size, 18)
                for (k in 0 until dots) {
                    val aa = k * 2.4f + (if (motion) flowT.value * 0.15f else 0f)
                    val rr = r * 0.75f * sqrt((k + 0.5f) / dots)
                    drawCircle(gc, 1.8f * density, Offset(o.x + cos(aa) * rr, o.y + sin(aa) * rr))
                }
                val m = measurer.measure("${g.name} ${g.blocks.size}", label)
                drawText(m, topLeft = Offset(o.x - m.size.width / 2f, o.y + r * 1.6f + 2 * density))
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
