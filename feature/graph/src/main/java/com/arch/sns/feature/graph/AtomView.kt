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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** 원자 보기에서 누른 것. */
sealed interface AtomTap {
    data object Core : AtomTap
    data class Block(val id: String) : AtomTap
    data class Row(val index: Int) : AtomTap
}

/**
 * 원자 보기(명세 "블록 하나 (원자 보기)"). 핵 = 블록, 전자 = 칸(보어 껍질, 한 바퀴 20초 × n),
 * 바깥 궤도 = 상위·하위·링크한 블록(한 바퀴 150초). 상위·하위 곡선은 핵에서, 링크는 그 칸 전자에서.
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
    previous: Map<String, String>,
    topPad: Float,
    bottomPad: Float,
    onTap: (AtomTap) -> Unit,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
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
        val ring = min(base * 0.44f, step * maxN + 70f * density)
        val electrons = mutableListOf<Pair<Offset, Float>>()
        var n = 1
        var u = 0
        atom.electrons.forEachIndexed { i, _ ->
            while (u + Bohr.capacity(n) <= i) { u += Bohr.capacity(n); n++ }
            val inShell = min(Bohr.capacity(n), atom.electrons.size - u)
            val a = -PI.toFloat() / 2 + n * 0.7f + 2 * PI.toFloat() * (i - u) / inShell + (if (motion) t * 2 * PI.toFloat() / (20f * n) else 0f)
            electrons += Offset(cx + cos(a) * step * n, cy + sin(a) * step * n) to a
        }
        val outerPos = outers.mapIndexed { i, _ ->
            val a = -PI.toFloat() / 2 + 2 * PI.toFloat() * i / maxOf(1, outers.size) + (if (motion) t * 2 * PI.toFloat() / 150f else 0f)
            Offset(cx + cos(a) * ring, cy + sin(a) * ring)
        }
        return Geometry(Offset(cx, cy), step, maxN, ring, electrons, outerPos)
    }

    Canvas(
        modifier.pointerInput(atom, editing, hideOthers) {
            detectTapGestures { p ->
                val g = geometry(size.width.toFloat(), size.height.toFloat(), atomT.value, density)
                var best: AtomTap? = null
                var bd = Float.MAX_VALUE
                fun consider(o: Offset, r: Float, t: AtomTap) {
                    val d = hypot(o.x - p.x, o.y - p.y)
                    if (d < r * density && d < bd) { bd = d; best = t }
                }
                g.electrons.forEachIndexed { i, (o, _) ->
                    val e = atom.electrons[i]
                    when {
                        editing && e.row != null -> consider(o, 20f, AtomTap.Row(e.row))
                        !editing && e.isLink -> consider(o, 18f, AtomTap.Block(e.targets.first().id))
                    }
                }
                if (!editing) {
                    g.outer.forEachIndexed { i, o -> consider(o, 24f, AtomTap.Block(outers[i].block.id)) }
                    consider(g.center, 26f, AtomTap.Core)
                }
                best?.let(tap)
            }
        },
    ) {
        val w = size.width
        val h = size.height
        drawRect(Color(0xFF0B1020))
        val g = geometry(w, h, atomT.value, density)
        val col = GraphColors.keyword(atom.core.keyword)
        val (cx, cy) = g.center
        drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.18f), col.copy(alpha = 0.06f), col.copy(alpha = 0f)), center = g.center, radius = g.ring * 1.1f), g.ring * 1.1f, g.center)
        for (n in 1..g.shells) drawCircle(col.copy(alpha = 0.18f), g.step * n, g.center, style = Stroke(0.6f * density))
        if (!hideOthers) {
            drawCircle(GraphColors.edge.copy(alpha = 0.12f), g.ring, g.center, style = Stroke(1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 10f))))
        }
        // 곡선: 상위(부모 → 핵), 하위(핵 → 자식), 링크(가리킨 블록 → 그 칸 전자)
        outers.forEachIndexed { i, o ->
            val at = g.outer[i]
            val oc = GraphColors.keyword(o.block.keyword)
            val near = o.electron?.let { g.electrons.getOrNull(it)?.first } ?: g.center
            val (from, to) = when (o.kind) {
                OuterKind.Parent -> at to g.center
                OuterKind.Child -> g.center to at
                OuterKind.Link -> at to near
            }
            curve(from, to, if (o.kind == OuterKind.Link) -0.24f else 0.16f, false, if (o.kind == OuterKind.Child) col else oc, flowT.value, i * 7 + 3, motion, 0.32f)
            drawCircle(Brush.radialGradient(listOf(oc.copy(alpha = 0.4f), oc.copy(alpha = 0f)), center = at, radius = 14 * density), 14 * density, at)
            drawCircle(oc, 4.5f * density, at)
            val below = at.y >= cy - 4 * density
            val rel = measurer.measure(o.label, subStyle.copy(color = if (o.kind == OuterKind.Link) GraphColors.muted else oc, fontWeight = FontWeight.SemiBold))
            val name = measurer.measure(o.block.title.take(18), titleStyle)
            val ty = if (below) at.y + 10 * density else at.y - 10 * density - rel.size.height - name.size.height
            drawText(rel, topLeft = Offset(at.x - rel.size.width / 2f, ty))
            drawText(name, topLeft = Offset(at.x - name.size.width / 2f, ty + rel.size.height))
        }
        if (extra > 0) {
            val m = measurer.measure("+$extra", subStyle)
            drawText(m, topLeft = Offset(cx - m.size.width / 2f, cy + g.ring + 20 * density))
        }
        // 전자(칸)
        atom.electrons.forEachIndexed { i, e ->
            val (o, a) = g.electrons[i]
            val vc = e.targets.firstOrNull()?.let { GraphColors.keyword(it.keyword) } ?: Color(0xFFF4F6FB)
            drawCircle(col.copy(alpha = 0.35f), 7 * density, o)
            drawCircle(if (e.bad) Color(0xFFFF8A8A) else vc, (if (e.isLink) 3.6f else 3f) * density, o)
            if (e.isLink) drawCircle(vc, 6 * density, o, style = Stroke(1f * density))
            if (editing && e.row == activeRow) drawCircle(Color.White, 10 * density, o, style = Stroke(1.5f * density))
            val k = measurer.measure("#${e.key}", keyStyle.copy(color = if (e.bad) Color(0xFFFF8A8A) else col))
            val v = measurer.measure(e.text.take(22) + if (e.unverified) " (확인 안 됨)" else "", valStyle.copy(color = if (e.isLink) vc else GraphColors.label))
            val prev = previous[e.key]?.takeIf { !editing && !e.isLink && it != e.text }?.let { measurer.measure("지난번 ${it.take(16)}", subStyle) }
            val lx = o.x + cos(a) * 14 * density
            val ly = o.y + sin(a) * 14 * density - k.size.height / 2f
            val wMax = maxOf(k.size.width, v.size.width, prev?.size?.width ?: 0)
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
            prev?.let { drawText(it, topLeft = Offset(xOf(it.size.width), ly + k.size.height + v.size.height)) }
        }
        // 핵
        drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.9f), col.copy(alpha = 0.35f), col.copy(alpha = 0f)), center = g.center, radius = 22 * density), 22 * density, g.center)
        drawCircle(col, 8 * density, g.center)
        val note = when {
            atom.electrons.isEmpty() -> "칸이 없는 블록"
            else -> null
        }
        note?.let {
            val m = measurer.measure(it, subStyle)
            drawText(m, topLeft = Offset(cx - m.size.width / 2f, cy + 26 * density))
        }
        val bottomNote = when {
            hideOthers && atom.outers.isNotEmpty() -> "링크된 블록 ${atom.outers.size}개 숨김"
            atom.outers.isEmpty() -> "이어진 블록이 없어요"
            else -> null
        }
        bottomNote?.let {
            val m = measurer.measure(it, subStyle)
            drawText(m, topLeft = Offset(cx - m.size.width / 2f, cy + (if (hideOthers) g.step * g.shells else g.ring) + 18 * density))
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
)
