package com.arch.sns.feature.graph

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** 원자 보기에서 누른 것. */
sealed interface AtomTap {
    data object Core : AtomTap
    /** 핵 꾹(2026-11-18): 상세가 아니라 메뉴. */
    data object CoreLong : AtomTap
    data class Block(val id: String) : AtomTap
    data class Row(val index: Int) : AtomTap
    /** 항목 꾹 → 값 편집(2026-11-18). */
    data class RowLong(val index: Int) : AtomTap
    /** 편집 중 우상 `-`로 칸 삭제(2026-11-18). */
    data class RowDelete(val index: Int) : AtomTap
    /** 주소·장소 칸: 카카오맵으로(2026-11-11). */
    data class MapLink(val url: String) : AtomTap
}

/**
 * 원자 보기(명세 "블록 하나 (원자 보기)"). 핵 = 블록, 전자 = 칸(보어 껍질, 한 바퀴 20초 × n),
 * 바깥 궤도 = 상위·하위·링크한 블록·이 블록을 링크한 블록(한 바퀴 150초). 상위·하위 곡선은 핵에서, 링크는 그 칸 전자에서,
 * 가리켜진 링크는 그 기록에서 핵 가장자리로 점선과 화살촉(2026-11-13).
 * [topPad]·[bottomPad]는 카드와 시간 줄·편집 칸을 피할 px.
 */
@Composable
fun AtomView(
    atom: Atom,
    atomT: State<Float>,
    flowT: State<Float>,
    motion: Boolean,
    hideOthers: Boolean,
    editing: Boolean,
    activeRow: Int?,
    topPad: Float,
    bottomPad: Float,
    onTap: (AtomTap) -> Unit,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val cover = atom.core.cover
    val hasCover = cover != null
    val keyStyle = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    val valStyle = TextStyle(color = GraphColors.label, fontSize = 11.sp)
    val subStyle = TextStyle(color = GraphColors.muted, fontSize = 10.sp)
    val titleStyle = TextStyle(color = GraphColors.label, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    val tap by rememberUpdatedState(onTap)
    val outers = if (hideOthers) emptyList() else atom.outers.take(24)
    val extra = if (hideOthers) 0 else atom.outers.size - outers.size

    // 배치(한 프레임의 자리를 계산하는 함수: 그리기와 누르기가 같이 쓴다)
    fun geometry(w: Float, h: Float, t: Float, density: Float): Geometry {
        val top = topPad
        val bottom = h - bottomPad
        val cx = w / 2
        val cy = top + (bottom - top) / 2
        val base = maxOf(120f * density, min(w, bottom - top))
        var maxN = 1
        var used = 0
        while (used + Bohr.capacity(maxN) < atom.electrons.size) { used += Bohr.capacity(maxN); maxN++ }
        val step = min(46f * density, base * 0.2f / maxN)
        // 대표 사진이 있으면 핵이 지름 56dp라 전자 껍질을 그만큼 바깥으로 민다(2026-11-10).
        val inner = if (hasCover) 24f * density else 0f
        val ring = min(base * 0.44f + inner, inner + step * maxN + 70f * density)
        val electrons = mutableListOf<Pair<Offset, Float>>()
        var n = 1
        var u = 0
        atom.electrons.forEachIndexed { i, _ ->
            while (u + Bohr.capacity(n) <= i) { u += Bohr.capacity(n); n++ }
            val inShell = min(Bohr.capacity(n), atom.electrons.size - u)
            val a = -PI.toFloat() / 2 + n * 0.7f + 2 * PI.toFloat() * (i - u) / inShell + (if (motion) t * 2 * PI.toFloat() / (20f * n) else 0f)
            electrons += Offset(cx + cos(a) * (inner + step * n), cy + sin(a) * (inner + step * n)) to a
        }
        val outerPos = outers.mapIndexed { i, _ ->
            val a = -PI.toFloat() / 2 + 2 * PI.toFloat() * i / maxOf(1, outers.size) + (if (motion) t * 2 * PI.toFloat() / 150f else 0f)
            Offset(cx + cos(a) * ring, cy + sin(a) * ring)
        }
        return Geometry(Offset(cx, cy), step, maxN, ring, electrons, outerPos, inner)
    }

    androidx.compose.foundation.layout.Box(modifier) {
    Canvas(
        Modifier.matchParentSize().pointerInput(atom, editing, hideOthers) {
            fun hit(p: Offset, long: Boolean): AtomTap? {
                val g = geometry(size.width.toFloat(), size.height.toFloat(), atomT.value, density)
                var best: AtomTap? = null
                var bd = Float.MAX_VALUE
                fun consider(o: Offset, r: Float, t: AtomTap) {
                    val d = hypot(o.x - p.x, o.y - p.y)
                    if (d < r * density && d < bd) { bd = d; best = t }
                }
                g.electrons.forEachIndexed { i, (o, _) ->
                    val e = atom.electrons[i]
                    if (editing && e.row != null) {
                        val badge = Offset(o.x + 10f * density, o.y - 10f * density)
                        if (hypot(badge.x - p.x, badge.y - p.y) < 12f * density) {
                            return AtomTap.RowDelete(e.row)
                        }
                    }
                    when {
                        editing && e.row != null -> consider(o, 20f, AtomTap.Row(e.row))
                        !editing && e.row != null && long -> consider(o, 20f, AtomTap.RowLong(e.row))
                        !editing && e.isLink -> consider(o, 18f, AtomTap.Block(e.targets.first().id))
                        !editing && e.mapUrl != null -> consider(o, 18f, AtomTap.MapLink(e.mapUrl))
                    }
                }
                if (!editing) {
                    g.outer.forEachIndexed { i, o -> consider(o, 24f, AtomTap.Block(outers[i].block.id)) }
                    consider(g.center, if (hasCover) 32f else 26f, if (long) AtomTap.CoreLong else AtomTap.Core)
                }
                return best
            }
            detectTapGestures(
                onLongPress = { p -> hit(p, long = true)?.let(tap) },
                onTap = { p -> hit(p, long = false)?.let(tap) },
            )
        },
    ) {
        val w = size.width
        val h = size.height
        drawRect(com.arch.sns.core.designsystem.ArchColors.skyEdge)
        val g = geometry(w, h, atomT.value, density)
        val col = GraphColors.keyword(atom.core.keyword)
        val (cx, cy) = g.center
        drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.18f), col.copy(alpha = 0.06f), col.copy(alpha = 0f)), center = g.center, radius = g.ring * 1.1f), g.ring * 1.1f, g.center)
        for (n in 1..g.shells) drawCircle(col.copy(alpha = 0.18f), g.inner + g.step * n, g.center, style = Stroke(0.6f * density))
        if (!hideOthers) {
            drawCircle(GraphColors.edge.copy(alpha = 0.12f), g.ring, g.center, style = Stroke(1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 10f))))
        }
        // 곡선: 상위(부모 → 핵), 하위(핵 → 자식), 링크(가리킨 블록 → 그 칸 전자)
        outers.forEachIndexed { i, o ->
            val at = g.outer[i]
            val oc = GraphColors.keyword(o.block.keyword)
            val near = o.electron?.let { g.electrons.getOrNull(it)?.first } ?: g.center
            // 가리켜진 링크(2026-11-13): 그 기록에서 핵 가장자리까지 점선, 핵 쪽에 작은 화살촉.
            val coreR = (if (hasCover) 34f else 14f) * density
            val edge = run {
                val dx = at.x - g.center.x; val dy = at.y - g.center.y
                val d = hypot(dx, dy).coerceAtLeast(1f)
                Offset(g.center.x + dx / d * coreR, g.center.y + dy / d * coreR)
            }
            val (from, to) = when (o.kind) {
                OuterKind.Parent -> at to g.center
                OuterKind.Child -> g.center to at
                OuterKind.Link -> at to near
                OuterKind.Backlink -> at to edge
            }
            val back = o.kind == OuterKind.Backlink
            curve(from, to, if (o.kind == OuterKind.Link || back) -0.24f else 0.16f, false, if (o.kind == OuterKind.Child) col else oc, flowT.value, i * 7 + 3, motion, if (back) 0.45f else 0.32f, dashed = back)
            if (back) {
                // 화살촉: 핵 가장자리에서 바깥쪽으로 벌어진 두 선.
                val dx = at.x - edge.x; val dy = at.y - edge.y
                val d = hypot(dx, dy).coerceAtLeast(1f)
                val ux = dx / d; val uy = dy / d
                val len = 7f * density; val wid = 4f * density
                val base = Offset(edge.x + ux * len, edge.y + uy * len)
                val ac = GraphColors.edge.copy(alpha = 0.7f)
                drawLine(ac, edge, Offset(base.x - uy * wid, base.y + ux * wid), 1.2f * density)
                drawLine(ac, edge, Offset(base.x + uy * wid, base.y - ux * wid), 1.2f * density)
            }
            drawCircle(Brush.radialGradient(listOf(oc.copy(alpha = 0.4f), oc.copy(alpha = 0f)), center = at, radius = 14 * density), 14 * density, at)
            drawCircle(oc, 4.5f * density, at)
            val below = at.y >= cy - 4 * density
            // 링크 상대는 이름표가 비어 있을 수 있다(같은 묶음, 2026-11-12): 그때는 타이틀만.
            val rel = o.label.takeIf { it.isNotBlank() }?.let { measurer.measure(it, subStyle.copy(color = if (o.kind == OuterKind.Link || o.kind == OuterKind.Backlink) GraphColors.muted else oc, fontWeight = FontWeight.SemiBold)) }
            val relH = rel?.size?.height ?: 0
            // 링크·가리킴 타이틀은 그 기록 분류 색(2026-11-17).
            val name = measurer.measure(
                o.block.title.take(18),
                if (o.kind == OuterKind.Link || o.kind == OuterKind.Backlink) titleStyle.copy(color = oc) else titleStyle,
            )
            val ty = if (below) at.y + 10 * density else at.y - 10 * density - relH - name.size.height
            if (rel != null) drawText(rel, topLeft = Offset(at.x - rel.size.width / 2f, ty))
            drawText(name, topLeft = Offset(at.x - name.size.width / 2f, ty + relH))
        }
        if (extra > 0) {
            val m = measurer.measure("+$extra", subStyle)
            drawText(m, topLeft = Offset(cx - m.size.width / 2f, cy + g.ring + 20 * density))
        }
        // 전자(칸)
        atom.electrons.forEachIndexed { i, e ->
            val (o, a) = g.electrons[i]
            val vc = e.targets.firstOrNull()?.let { GraphColors.keyword(it.keyword) } ?: GraphColors.label
            drawCircle(col.copy(alpha = 0.35f), 7 * density, o)
            drawCircle(if (e.bad) StatusColors.dangerOnDark else vc, (if (e.isLink) 3.6f else 3f) * density, o)
            if (e.isLink || e.mapUrl != null) drawCircle(vc, 6 * density, o, style = Stroke(1f * density))
            if (editing && e.row == activeRow) drawCircle(GraphColors.label, 10 * density, o, style = Stroke(1.5f * density))
            // 편집 중 우상 `-`(2026-11-18).
            if (editing && e.row != null) {
                val badge = Offset(o.x + 10f * density, o.y - 10f * density)
                drawCircle(StatusColors.dangerOnDark, 7f * density, badge)
                val minus = measurer.measure("−", keyStyle.copy(color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold))
                drawText(minus, topLeft = Offset(badge.x - minus.size.width / 2f, badge.y - minus.size.height / 2f))
            }
            val k = measurer.measure("#${e.key}", keyStyle.copy(color = if (e.bad) StatusColors.dangerOnDark else col))
            val v = measurer.measure(clip16(e.text) + if (e.unverified) " (확인 안 됨)" else "", valStyle.copy(color = if (e.isLink || e.mapUrl != null) vc else GraphColors.label))
            val lx = o.x + cos(a) * 14 * density
            val ly = o.y + sin(a) * 14 * density - k.size.height / 2f
            val wMax = maxOf(k.size.width, v.size.width)
            val left = when {
                cos(a) > 0.3f -> lx
                cos(a) < -0.3f -> lx - wMax
                else -> lx - wMax / 2f
            }
            fun xOf(width: Int) = when {
                cos(a) > 0.3f -> left
                cos(a) < -0.3f -> left + wMax - width
                else -> left + (wMax - width) / 2f
            }
            drawText(k, topLeft = Offset(xOf(k.size.width), ly))
            drawText(v, topLeft = Offset(xOf(v.size.width), ly + k.size.height))
        }
        // 핵
        if (hasCover) {
            // 대표 사진 핵: 종류 색 빛 + 고리(사진은 위에 겹친 원 사진, 지름 56dp).
            drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.55f), col.copy(alpha = 0f)), center = g.center, radius = 46 * density), 46 * density, g.center)
            drawCircle(col, 30.5f * density, g.center, style = Stroke(3f * density))
        } else {
            drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.9f), col.copy(alpha = 0.35f), col.copy(alpha = 0f)), center = g.center, radius = 22 * density), 22 * density, g.center)
            drawCircle(col, 8 * density, g.center)
        }
        val note = when {
            // 항목이 없으면 안내 대신 타이틀(2026-11-14).
            atom.electrons.isEmpty() -> atom.core.title.trim().takeIf { it.isNotEmpty() }?.let { if (it.length > 24) it.take(23) + "…" else it }
            else -> null
        }
        note?.let {
            val m = measurer.measure(it, subStyle)
            drawText(m, topLeft = Offset(cx - m.size.width / 2f, cy + (if (hasCover) 38 else 26) * density))
        }
        val bottomNote = when {
            atom.outers.isEmpty() -> "이어진 기록이 없어요"
            else -> null
        }
        bottomNote?.let {
            val m = measurer.measure(it, subStyle)
            drawText(m, topLeft = Offset(cx - m.size.width / 2f, cy + g.ring + 18 * density))
        }
    }
    // 대표 사진(2026-11-10): 핵 자리에 지름 56dp 원으로 잘라 겹친다. 작은 사진(256px)을 쓴다.
    if (cover != null) {
        val d = androidx.compose.ui.platform.LocalDensity.current
        androidx.compose.foundation.layout.Box(
            Modifier.matchParentSize().layout { m, c ->
                val size = (56 * d.density).toInt()
                val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(size, size))
                layout(c.maxWidth, c.maxHeight) {
                    val cy = topPad + (c.maxHeight - bottomPad - topPad) / 2f
                    p.place((c.maxWidth / 2f - size / 2f).toInt(), (cy - size / 2f).toInt())
                }
            },
        ) {
            com.arch.sns.core.ui.RemoteImage(
                com.arch.sns.core.domain.graph.GraphWire.thumbOf(cover).takeIf { cover.startsWith("users/") } ?: cover,
                Modifier.matchParentSize().clip(androidx.compose.foundation.shape.CircleShape),
                contentDescription = "${atom.core.title} 대표 사진",
            )
        }
    }
    }
}

internal data class Geometry(
    val center: Offset,
    val step: Float,
    val shells: Int,
    val ring: Float,
    val electrons: List<Pair<Offset, Float>>,
    val outer: List<Offset>,
    /** 대표 사진 때문에 껍질을 바깥으로 민 거리(사진이 없으면 0). */
    val inner: Float = 0f,
)

/** 전자 값은 16자까지, 넘으면 …(2026-11-10). 전체 값은 블록 시트에서 본다. */
internal fun clip16(text: String): String {
    val cps = text.codePointCount(0, text.length)
    if (cps <= 16) return text
    return text.substring(0, text.offsetByCodePoints(0, 15)) + "…"
}
