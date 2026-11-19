package com.arch.sns.feature.graph

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphLayout
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** 화면 카메라. 세계 좌표 (x, y)가 화면 가운데, s는 세계 1 단위의 px. */
@Stable
class Camera {
    var x by mutableFloatStateOf(0f)
    var y by mutableFloatStateOf(0f)
    var s by mutableFloatStateOf(1f)
    /** 가장 멀리 볼 수 있는 배율. 전체 맞춤보다 조금 더 작게(블록이 아주 많아도 끝까지 축소되게, 2026-11-10). */
    var minS = 0.02f

    fun toScreen(wx: Float, wy: Float, w: Float, h: Float) = Offset((wx - x) * s + w / 2, (wy - y) * s + h / 2)

    fun zoomAt(factor: Float, sx: Float, sy: Float, w: Float, h: Float) {
        val wx = (sx - w / 2) / s + x
        val wy = (sy - h / 2) / s + y
        s = (s * factor).coerceIn(minS, 8f)
        x = wx - (sx - w / 2) / s
        y = wy - (sy - h / 2) / s
    }
}

enum class Level { Far, Galaxy, Close }

/** 확대 단계: 껍질 간격이 화면에서 몇 px인가. */
fun levelOf(layout: GraphLayout, cam: Camera): Level {
    val gap = layout.shellGap * cam.s
    return when {
        gap < 5f -> Level.Far
        gap < 20f -> Level.Galaxy
        else -> Level.Close
    }
}

/** 찾은 곳 둘레에 화면 블록 수가 count개쯤 들어오는 배율(위치 보기). */
fun scaleFor(layout: GraphLayout, id: String, t: Float, w: Float, h: Float, count: Int = 19): Float {
    val (bx, by) = layout.position(id, t) ?: return 1f
    val th = layout.blocks.keys.filter { it != id }.mapNotNull { other ->
        val (x, y) = layout.position(other, t) ?: return@mapNotNull null
        min(w * 0.5f / maxOf(1e-3f, abs(x - bx)), h * 0.5f / maxOf(1e-3f, abs(y - by)))
    }.sortedDescending()
    return (th.getOrNull(minOf(count - 1, th.lastIndex)) ?: 1f).times(0.999f).coerceIn(0.05f, 6f)
}

/**
 * 전체 화면(명세 "우주 보기"). Canvas 하나에 그린다: 은하·들판, 키워드 구름, 껍질, 상위·링크 곡선과 흐르는 점, 블록, 이름.
 * [simT]는 회전 시간, [flowT]는 흐르는 점 시간(초). 블록을 누르면 [onTap].
 */
@Composable
fun Universe(
    graph: ConnectionGraph,
    layout: GraphLayout,
    camera: Camera,
    simT: State<Float>,
    flowT: State<Float>,
    motion: Boolean,
    highlightId: String?,
    onTap: (String?) -> Unit,
    onCounts: (Int, Int, Int) -> Unit,
    modifier: Modifier = Modifier,
    /** 정한 묶음 이름(은하 차례 → 이름, 2026-11-11). 없으면 자동 이름. */
    names: Map<Int, String> = emptyMap(),
    /** 메모 꼬리표를 그릴까. 전체 지도에서는 그리지 않는다(2026-11-16). */
    memoTags: Boolean = false,
) {
    // 접힌 같은 기록을 가리키면 대표 점을 밝힌다(2026-11-15).
    val highlight = highlightId?.let { graph.repOf(it) }
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(color = GraphColors.label, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    // 메모 꼬리표 글자(2026-11-16): 타이틀은 매거진 세리프, 위 줄은 작은 산세리프.
    // 지도 위 종이 꼬리표는 늘 밝은 종이(테마와 무관).
    val tagTitle = TextStyle(color = com.arch.sns.core.designsystem.ArchPaperLight.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, fontFamily = com.arch.sns.core.designsystem.SerifFamily)
    val tagSub = TextStyle(color = com.arch.sns.core.designsystem.ArchPaperLight.sub, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    val nameStyle = TextStyle(color = GraphColors.label.copy(alpha = 0.75f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
    val tapHandler by rememberUpdatedState(onTap)
    val countsHandler by rememberUpdatedState(onCounts)
    var frame = 0

    Canvas(
        modifier
            .pointerInput(layout) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    camera.x -= pan.x / camera.s
                    camera.y -= pan.y / camera.s
                    if (zoom != 1f) camera.zoomAt(zoom, centroid.x, centroid.y, size.width.toFloat(), size.height.toFloat())
                }
            }
            .pointerInput(layout, graph) {
                detectTapGestures { p ->
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    var best: String? = null
                    var bd = 24f * density
                    for (id in layout.blocks.keys) {
                        val (x, y) = layout.position(id, simT.value) ?: continue
                        val o = camera.toScreen(x, y, w, h)
                        val d = hypot(o.x - p.x, o.y - p.y)
                        if (d < bd) { bd = d; best = id }
                    }
                    if (best == null && levelOf(layout, camera) == Level.Far) {
                        // 멀리서 은하를 누르면 그 은하로 확대
                        layout.galaxies.firstOrNull { g ->
                            val o = camera.toScreen(g.x, g.y, w, h)
                            hypot(o.x - p.x, o.y - p.y) < g.radius * camera.s
                        }?.let { g ->
                            camera.x = g.x; camera.y = g.y; camera.s = min(w, h) * 0.46f / g.radius
                            return@detectTapGestures
                        }
                    }
                    tapHandler(best)
                }
            },
    ) {
        val t = simT.value
        val ft = flowT.value
        val w = size.width
        val h = size.height
        drawRect(
            Brush.radialGradient(
                listOf(GraphColors.canvasGlow, GraphColors.canvasEdge),
                center = Offset(w / 2, h * 0.45f),
                radius = maxOf(w, h) * 0.8f,
            ),
        )
        val level = levelOf(layout, camera)
        val s = camera.s
        val visible = layout.galaxies.filter { g ->
            val o = camera.toScreen(g.x, g.y, w, h)
            val r = g.radius * s
            o.x + r > -40 && o.x - r < w + 40 && o.y + r > -40 && o.y - r < h + 40
        }
        // 구름과 껍질
        for (g in visible) {
            if (g.isField) {
                val o = camera.toScreen(g.x, g.y, w, h)
                drawCircle(GraphColors.muted.copy(alpha = 0.25f), g.radius * s, o, style = Stroke(1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 10f))))
            }
            layout.clouds[g.index].forEachIndexed { ci, c ->
                val (cx, cy) = layout.cloudCenter(g.index, ci, t)
                val o = camera.toScreen(cx, cy, w, h)
                val r = c.radius * s
                if (r < 1f) return@forEachIndexed
                val col = GraphColors.keyword(c.keyword)
                drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.26f), col.copy(alpha = 0.10f), col.copy(alpha = 0f)), center = o, radius = r), r, o)
                if (level != Level.Far) {
                    for (n in 1..minOf(c.shellCount, 7)) drawCircle(col.copy(alpha = 0.10f), layout.shellGap * n * s, o, style = Stroke(1f))
                }
            }
        }
        // 궤도 고리(2026-11-16): 하위가 도는 둘레. 핵 둘레는 조금 진하게.
        if (level != Level.Far) {
            val visibleGal = visible.map { it.index }.toSet()
            for (ring in layout.rings) {
                if (ring.galaxy !in visibleGal) continue
                if (ring.depth >= 1 && level != Level.Close) continue
                val (cx, cy) = layout.position(ring.center, t) ?: continue
                val rr = ring.radius * s
                if (rr < 2f) continue
                drawCircle(GraphColors.edge.copy(alpha = if (ring.depth == 0) 0.16f else 0.10f), rr, camera.toScreen(cx, cy, w, h), style = Stroke(if (ring.depth == 0) 0.8f * density else 0.6f * density))
            }
        }
        // 화면 자리
        val pos = HashMap<String, Offset>()
        val visibleIdx = visible.map { it.index }.toSet()
        for ((id, p) in layout.blocks) {
            if (p.galaxy !in visibleIdx) continue
            // 손자(깊이 2)와 그 곁 먼지는 가까이 확대했을 때만(2026-11-16).
            if (p.parent != null && (p.depth >= 2 || p.dust) && level != Level.Close) continue
            val (x, y) = layout.position(id, t) ?: continue
            pos[id] = camera.toScreen(x, y, w, h)
        }
        // 상위·하위 곡선과 흐르는 점(제공한 블록 → 요청한 블록). 기록 링크는 그리지 않는다(2026-11-16, 원자 보기에서만).
        if (level != Level.Far) {
            var i = 0
            // 같은 기록은 대표 점 하나라(2026-11-15) 접힌 기록의 선도 대표 점끼리 잇고, 겹치는 선은 한 번만.
            val drawn = HashSet<String>()
            for (b in graph.blocks) {
                val me = graph.repOf(b.id)
                val to = pos[me] ?: continue
                val parent = graph.parentOf(b)
                if (parent != null) {
                    val pid = graph.repOf(parent.id)
                    // 궤도로 이미 보이는 상위·하위는 선을 긋지 않는다(2026-11-16).
                    if (layout.blocks[me]?.parent == pid) continue
                    if (drawn.add("p$pid>$me")) pos[pid]?.let { from -> curve(from, to, 0.16f, me == highlight || pid == highlight, GraphColors.keyword(parent.keyword), ft, i++, motion, 0.20f) }
                }
            }
        }
        // 메모 꼬리표(2026-11-16): 최근 2주 안에 쓰거나 고친 기록(과 고른 기록)은 종이 쪽지로 떠오른다.
        // 내용은 분류 · 타이틀 · 언제만. 위 줄 분류 색 점 + "분류 · 언제"(작게, 흐리게), 아래 줄 세리프 타이틀.
        // 오른쪽 위 모서리를 접은 종이, 아래 그림자, 점과는 점선. 최근 것부터 점 오른쪽(넘치면 왼쪽), 겹치면 빼고 화면에 8개까지.
        val tagRects = ArrayList<androidx.compose.ui.geometry.Rect>()
        val tagged = HashSet<String>()
        val tagDraws = ArrayList<() -> Unit>()
        if (memoTags && level != Level.Far) {
            val now = System.currentTimeMillis()
            val touched = { b: com.arch.sns.core.domain.graph.GraphBlock -> maxOf(b.createdAt, b.updatedAt) }
            val cand = pos.keys.mapNotNull { graph.byId[it] }
                .filter { b -> val o = pos.getValue(b.id); o.x in 0f..w && o.y in 0f..h && (b.id == highlight || now - touched(b) <= 14L * 86_400_000L) }
                .sortedWith(compareByDescending<com.arch.sns.core.domain.graph.GraphBlock> { it.id == highlight }.thenByDescending { touched(it) })
            val gap = 4 * density
            for (b in cand) {
                if (tagRects.size >= 8) break
                val o = pos.getValue(b.id)
                // ×N은 붙이지 않는다. 위 줄은 `@분류`(왼쪽)와 언제(오른쪽, D·M·Y), 아래 줄은 큰 세리프 타이틀(2026-11-16 세 번째).
                val title = b.title.let { if (it.length > 12) it.take(11) + "…" else it }
                val days = ((now - touched(b)) / 86_400_000L).toInt().coerceAtLeast(0)
                val whenText = when { days < 30 -> "${days}D"; days < 365 -> "${days / 30}M"; else -> "${days / 365}Y" }
                val m1 = measurer.measure(title, tagTitle)
                val mk = measurer.measure("@" + b.keyword, tagSub)
                val mw = measurer.measure(whenText, tagSub)
                val tw = maxOf(m1.size.width + 24 * density, mk.size.width + mw.size.width + 40 * density, 112 * density)
                val th = 46 * density
                fun rect(left: Float) = androidx.compose.ui.geometry.Rect(left, o.y - th / 2, left + tw, o.y + th / 2)
                fun clash(rc: androidx.compose.ui.geometry.Rect) = tagRects.any { it.inflate(gap).overlaps(rc) }
                var rc = rect(o.x + 12 * density)
                if (rc.right > w - 6 * density || clash(rc)) rc = rect(o.x - 12 * density - tw)
                if (rc.left < 6 * density || rc.top < 56 * density || rc.bottom > h - 80 * density || clash(rc)) continue
                tagRects += rc
                tagged += b.id
                val col = GraphColors.keyword(b.keyword)
                val box = rc
                tagDraws += {
                    val d = density
                    val edgeX = if (box.left < o.x) box.right else box.left
                    drawLine(Paper.bg.copy(alpha = 0.7f), o, Offset(edgeX, o.y), strokeWidth = 1.2f * d, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2 * d, 3 * d)))
                    drawCircle(Paper.bg, 1.5f * d, o)
                    // 그림자
                    drawRoundRect(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f), topLeft = box.topLeft + Offset(1.5f * d, 3 * d), size = box.size, cornerRadius = androidx.compose.ui.geometry.CornerRadius(8 * d))
                    // 종이: 오른쪽 위 모서리를 접은 모양
                    val k = 10 * d
                    val rr = 8 * d
                    val paper = Path().apply {
                        moveTo(box.left + rr, box.top)
                        lineTo(box.right - k, box.top)
                        lineTo(box.right, box.top + k)
                        lineTo(box.right, box.bottom - rr)
                        quadraticTo(box.right, box.bottom, box.right - rr, box.bottom)
                        lineTo(box.left + rr, box.bottom)
                        quadraticTo(box.left, box.bottom, box.left, box.bottom - rr)
                        lineTo(box.left, box.top + rr)
                        quadraticTo(box.left, box.top, box.left + rr, box.top)
                        close()
                    }
                    drawPath(paper, com.arch.sns.core.designsystem.ArchColors.tagCream)
                    // 위 테두리 분류 색 띠(4dp)
                    clipPath(paper) { drawRect(col, topLeft = box.topLeft, size = androidx.compose.ui.geometry.Size(box.width, 4 * d)) }
                    val fold = Path().apply {
                        moveTo(box.right - k, box.top)
                        lineTo(box.right - k, box.top + k)
                        lineTo(box.right, box.top + k)
                        close()
                    }
                    drawPath(fold, com.arch.sns.core.designsystem.ArchColors.tagFold)
                    // 위 줄: @분류 왼쪽, 언제 오른쪽
                    drawText(mk, topLeft = Offset(box.left + 11 * d, box.top + 8 * d))
                    drawText(mw, topLeft = Offset(box.right - k - 4 * d - mw.size.width, box.top + 8 * d))
                    // 아래 줄: 타이틀(세리프)
                    drawText(m1, topLeft = Offset(box.left + 11 * d, box.top + 22 * d))
                }
            }
        }
        // 블록
        val sz = kotlin.math.sqrt(s).coerceIn(0.6f, 1.6f)
        var shown = 0
        // 이름표 후보(2026-11-17): 점을 다 그린 뒤 중요한 것부터 놓고, 먼저 놓인 이름과 겹치면 숨긴다(확대하면 더 보인다).
        data class NameTag(val id: String, val o: Offset, val r: Float, val rank: Int, val links: Int)
        val nameTags = ArrayList<NameTag>()
        for ((id, o) in pos) {
            if (o.x < -10 || o.x > w + 10 || o.y < -10 || o.y > h + 10) continue
            val b = graph.byId[id] ?: continue
            shown++
            val links = graph.linkCount(b)
            val dust = layout.blocks[id]?.dust == true
            val core = layout.blocks[id]?.core == true
            val r = (if (dust) 1f else 1.6f + minOf(links, 8) * 0.45f) * sz * (if (level == Level.Far) 0.7f else 1f) * (if (core) 1.8f else 1f) * density
            val col = GraphColors.keyword(b.keyword)
            if (id == highlight) drawCircle(GraphColors.label, r + 4 * density, o, style = Stroke(1.5f * density))
            if (level != Level.Far && links >= 3) {
                drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.35f), col.copy(alpha = 0f)), center = o, radius = r * 3), r * 3, o)
            }
            drawCircle(col, r, o)
            if (id !in tagged && !dust && (level == Level.Close || (level == Level.Galaxy && (links >= 6 || id == highlight || core)))) {
                // 차례: 보던 기록, 핵, 얕은 깊이, 링크 많은 순.
                val depth = layout.blocks[id]?.depth ?: 0
                nameTags += NameTag(id, o, r, when { id == highlight -> 0; core -> 1; else -> 2 + depth }, links)
            }
        }
        // 이름표: 서로 겹치지 않게(여백 3dp). ×N은 쓰지 않는다(2026-11-16).
        val placedNames = ArrayList<androidx.compose.ui.geometry.Rect>()
        val namePad = 3 * density
        for (n in nameTags.sortedWith(compareBy<NameTag> { it.rank }.thenByDescending { it.links })) {
            val b = graph.byId[n.id] ?: continue
            val text = measurer.measure(b.title.take(24), labelStyle)
            val tl = Offset(n.o.x - text.size.width / 2f, n.o.y + n.r + 2 * density)
            val lr = androidx.compose.ui.geometry.Rect(tl, androidx.compose.ui.geometry.Size(text.size.width.toFloat(), text.size.height.toFloat()))
            val wide = lr.inflate(namePad)
            // 꼬리표나 먼저 놓인 이름과 겹치면 숨긴다.
            if (tagRects.any { it.overlaps(lr) } || placedNames.any { it.overlaps(wide) }) continue
            placedNames += wide
            drawText(text, topLeft = tl)
        }
        tagDraws.forEach { it() }
        // 멀리서는 은하 이름
        if (level == Level.Far) {
            for (g in visible) {
                val gName = names[g.index] ?: g.name
                if (g.isField || g.radius * s < 26 || gName.isBlank()) continue
                val o = camera.toScreen(g.x, g.y, w, h)
                val text = measurer.measure(gName.take(20), nameStyle)
                drawText(text, topLeft = Offset(o.x - text.size.width / 2f, o.y + g.radius * s + 4 * density))
            }
        }
        if (frame++ % 15 == 0) {
            var links = 0
            for (b in graph.blocks) {
                if (b.id !in pos) continue
                graph.parentOf(b)?.let { if (graph.repOf(it.id) in pos) links++ }
                links += graph.linkTargets(b).count { it.first.id in pos && graph.sameGalaxy(b.id, it.first.id) }
            }
            val galaxies = visible.count { g -> !g.isField && layout.blocks.values.any { it.galaxy == g.index && it.id in pos } }
            countsHandler(shown, galaxies, links)
        }
    }
}

/** 두 점 사이 2차 곡선과, 그 위를 지나가는 점(3초에 한 번, 시작 시점은 곡선마다 다르게). */
internal fun DrawScope.curve(
    from: Offset,
    to: Offset,
    bend: Float,
    hot: Boolean,
    color: androidx.compose.ui.graphics.Color,
    flowT: Float,
    seed: Int,
    motion: Boolean,
    alpha: Float,
    /** 점선(가리켜진 링크, 2026-11-13). */
    dashed: Boolean = false,
) {
    val mx = (from.x + to.x) / 2
    val my = (from.y + to.y) / 2
    val c = Offset(mx - (to.y - from.y) * bend, my + (to.x - from.x) * bend)
    val path = Path().apply { moveTo(from.x, from.y); quadraticTo(c.x, c.y, to.x, to.y) }
    drawPath(
        path,
        if (hot) color.copy(alpha = 0.9f) else GraphColors.edge.copy(alpha = alpha),
        style = Stroke(
            if (hot) 1.6f * density else 1f * density,
            pathEffect = if (dashed) androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5f * density, 5f * density)) else null,
        ),
    )
    if (!motion) return
    val phase = ((seed * 0.6180339f) % 1f)
    val u = ((flowT / 3f + phase) % 1f)
    val p = quadPoint(from, c, to, u)
    val fade = sin(PI.toFloat() * u)
    drawCircle(color.copy(alpha = (if (hot) 1f else 0.75f) * fade), (if (hot) 2.6f else 1.8f) * density, p)
}

internal fun quadPoint(a: Offset, c: Offset, b: Offset, t: Float): Offset {
    val u = 1 - t
    return Offset(u * u * a.x + 2 * u * t * c.x + t * t * b.x, u * u * a.y + 2 * u * t * c.y + t * t * b.y)
}
