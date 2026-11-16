package com.arch.sns.core.domain.graph

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * 연결 화면의 배치(명세 "우주 보기", 2026-11-09). 같은 데이터면 늘 같은 자리.
 *
 * 좌표는 세계 단위이고, 껍질 사이 간격이 [shellGap]이다. 화면은 이 좌표에 확대 배율을 곱해 그린다.
 * 움직임은 시간 t(초)만 넣으면 계산된다: 껍질은 한 바퀴 [shellPeriod]×n 초, 구름은 은하 둘레를 [cloudPeriod] 초.
 */
class GraphLayout(
    val graph: ConnectionGraph,
    val shellGap: Float = 16f,
    val shellPeriod: Float = 40f,
    val cloudPeriod: Float = 900f,
) {
    data class GalaxyPlace(val index: Int, val isField: Boolean, val x: Float, val y: Float, val radius: Float, val name: String)

    data class CloudPlace(
        val galaxy: Int,
        val keyword: String,
        /** 은하 가운데에서 구름 가운데까지. 큰 구름 하나는 0(가운데). */
        val ringRadius: Float,
        val ringAngle: Float,
        val radius: Float,
        val shellCount: Int,
    )

    data class BlockPlace(
        val id: String,
        val galaxy: Int,
        val cloud: Int,
        /** 1부터. 넘친 먼지는 [Bohr.MAX_SHELLS] + 1. */
        val shell: Int,
        val baseAngle: Float,
        val orbit: Float,
        /** 은하 핵(최상위 부모). 은하 가운데에 크게. */
        val core: Boolean = false,
        /** 궤도 배치(2026-11-16)에서 이 기록이 도는 중심 기록(상위). null이면 구름 가운데를 돈다. */
        val parent: String? = null,
        /** 궤도 깊이(핵의 하위 1, 손자 2, 3). 깊을수록 천천히 돈다. */
        val depth: Int = 0,
    ) {
        val dust: Boolean get() = shell > Bohr.MAX_SHELLS
    }

    /** 궤도 고리 하나: [center] 기록 둘레 반지름 [radius]. 화면이 흐린 원으로 그린다. */
    data class Ring(val galaxy: Int, val center: String, val radius: Float, val depth: Int)

    val galaxies: List<GalaxyPlace>
    val clouds: List<List<CloudPlace>>
    val blocks: Map<String, BlockPlace>
    /** 궤도 고리들(핵이 있는 은하만). */
    val rings: List<Ring>

    init {
        val cloudOut = mutableListOf<List<CloudPlace>>()
        val blockOut = HashMap<String, BlockPlace>()
        val radii = mutableListOf<Float>()
        val ringOut = mutableListOf<Ring>()
        for (g in graph.galaxies) {
            // 궤도 배치(2026-11-16): 핵이 있는 은하는 분류 구름 대신, 상위가 핵이고 하위가 그 둘레 궤도를 돈다.
            if (g.core != null) {
                val ext = orbitGalaxy(g, blockOut, ringOut)
                cloudOut += listOf(CloudPlace(g.index, g.core.keyword, 0f, 0f, ext, 0))
                radii += ext + 14f
                continue
            }
            val sizes = g.clouds.map { c -> shellGap * (c.shells.size.coerceAtLeast(1) + 0.8f) }
            val gap = if (g.isField) 18f else 10f
            val circ = sizes.sumOf { (2 * it + gap).toDouble() }.toFloat()
            var ringR = 0f
            // 핵이 있으면(2026-11-10) 가운데는 핵이고 구름은 모두 그 둘레를 돈다.
            val coreR = if (g.core != null) shellGap * 1.6f else 0f
            if (g.core != null && sizes.isNotEmpty()) {
                ringR = max(circ / (2 * PI.toFloat()), coreR + sizes.max() + gap)
            } else if (sizes.size > 1) {
                ringR = max(circ / (2 * PI.toFloat()), sizes[0] + sizes[1] + gap)
                if (!g.isField) ringR *= 0.62f
            }
            val places = mutableListOf<CloudPlace>()
            var acc = 0f
            g.clouds.forEachIndexed { ci, c ->
                val r = sizes[ci]
                val angle = if (circ > 0f) 2 * PI.toFloat() * (acc + r) / circ else 0f
                acc += 2 * r + gap
                // 핵이 없으면 은하에서 가장 큰 구름이 가운데(들판은 모두 둘레에).
                val center = g.core == null && !g.isField && ci == 0 && sizes.size > 1
                places += CloudPlace(g.index, c.keyword, if (center || (g.core == null && sizes.size == 1)) 0f else ringR, if (center) 0f else angle, r, c.shells.size)
                c.shells.forEachIndexed { si, shell ->
                    val n = si + 1
                    shell.forEachIndexed { k, b ->
                        blockOut[b.id] = BlockPlace(b.id, g.index, ci, n, n * 0.9f + 2 * PI.toFloat() * k / shell.size, shellGap * n)
                    }
                }
                c.overflow.forEachIndexed { k, b ->
                    val h = (b.id.hashCode() and 0x7fffffff) % 1000 / 1000f
                    blockOut[b.id] = BlockPlace(b.id, g.index, ci, Bohr.MAX_SHELLS + 1, 2 * PI.toFloat() * h + k * 0.37f, shellGap * (Bohr.MAX_SHELLS + 1 + h * 1.5f))
                }
            }
            g.core?.let { core ->
                // 핵은 맨 뒤의 작은 구름 하나(가운데, 껍질 없음).
                blockOut[core.id] = BlockPlace(core.id, g.index, places.size, 1, 0f, 0f, core = true)
                places += CloudPlace(g.index, core.keyword, 0f, 0f, coreR, 0)
            }
            cloudOut += places
            radii += (places.maxOfOrNull { it.ringRadius + it.radius } ?: 40f) + 14f
        }
        clouds = cloudOut
        blocks = blockOut
        rings = ringOut
        galaxies = placeGalaxies(radii)
    }

    /**
     * 궤도 배치: 핵 둘레에 하위, 하위 둘레에 손자… [ORBIT_DEPTH]단계까지 고리로, 더 깊은 기록은 그 단계 기록 곁 먼지.
     * 고리는 보어 껍질처럼 2n²개씩, 하위가 많은 기록일수록 둘레를 넓힌다. 같은 기록은 대표 하나(하위는 모든 같은 기록의 하위를 합침).
     * 핵에서 닿지 않는 기록(드묾)은 맨 바깥 고리에. 돌려줌: 핵에서 가장 바깥까지의 반지름.
     */
    private fun orbitGalaxy(g: Galaxy, out: HashMap<String, BlockPlace>, ringOut: MutableList<Ring>): Float {
        val core = g.core!!
        val members = g.blocks.map { it.id }.toSet()
        val placed = HashSet<String>()
        fun kids(b: GraphBlock): List<GraphBlock> =
            graph.sameRecords(b).ifEmpty { listOf(b) }
                .flatMap { graph.children[it.id].orEmpty() }
                .map { graph.repOf(it.id) }.distinct()
                .filter { it in members && it != b.id && it !in placed }
                .mapNotNull { graph.byId[it] }
                .sortedWith(compareByDescending<GraphBlock> { graph.linkCount(it) }.thenByDescending { it.updatedAt }.thenBy { it.id })
        fun deep(b: GraphBlock, acc: MutableList<GraphBlock>): List<GraphBlock> {
            for (c in kids(b)) { if (placed.add(c.id)) { acc += c; deep(c, acc) } }
            return acc
        }
        /** b를 중심으로 하위를 놓고 b의 바깥 반지름을 돌려준다. */
        fun build(b: GraphBlock, depth: Int): Float {
            val self = if (depth == 0) shellGap * 1.1f else 5f
            if (depth >= ORBIT_DEPTH) {
                val dust = deep(b, mutableListOf())
                dust.forEachIndexed { k, d -> out[d.id] = BlockPlace(d.id, g.index, 0, Bohr.MAX_SHELLS + 1, k * 2.4f, 5f + (k % 3) * 1.6f, parent = b.id, depth = depth + 1) }
                return if (dust.isEmpty()) 3f else 8f
            }
            val cs = kids(b)
            cs.forEach { placed += it.id }
            val exts = cs.associate { it.id to build(it, depth + 1) }
            var n = 1
            var used = 0
            var prevR = self
            var prevExt = 0f
            while (used < cs.size) {
                val arr = cs.subList(used, minOf(cs.size, used + Bohr.capacity(n)))
                used += arr.size
                val mx = arr.maxOf { exts.getValue(it.id) }
                val circ = arr.sumOf { (2 * exts.getValue(it.id) + 6f).toDouble() }.toFloat()
                val rr = max(prevR + prevExt + mx + if (depth == 0) 10f else 5f, circ / (2 * PI.toFloat()))
                val off = n * 0.9f + depth * 0.7f
                arr.forEachIndexed { k, c -> out[c.id] = BlockPlace(c.id, g.index, 0, n, off + 2 * PI.toFloat() * k / arr.size, rr, parent = b.id, depth = depth + 1) }
                ringOut += Ring(g.index, b.id, rr, depth)
                prevR = rr
                prevExt = mx
                n++
            }
            return if (cs.isEmpty()) (if (depth == 0) self else 3f) else prevR + prevExt
        }
        placed += core.id
        out[core.id] = BlockPlace(core.id, g.index, 0, 1, 0f, 0f, core = true)
        var ext = build(core, 0)
        val rest = g.blocks.filter { it.id !in placed }
        if (rest.isNotEmpty()) {
            val rr = ext + 12f
            rest.forEachIndexed { k, b -> out[b.id] = BlockPlace(b.id, g.index, 0, Bohr.MAX_SHELLS, 2 * PI.toFloat() * k / rest.size, rr, parent = core.id, depth = 1) }
            ringOut += Ring(g.index, core.id, rr, 0)
            ext = rr + 4f
        }
        return ext
    }

    /** 큰 은하부터 나선을 따라 겹치지 않는 자리에. 들판은 마지막(바깥쪽). */
    private fun placeGalaxies(radii: List<Float>): List<GalaxyPlace> {
        data class P(val x: Float, val y: Float, val r: Float)
        val placed = arrayOfNulls<P>(radii.size)
        val done = mutableListOf<P>()
        for (i in radii.indices) {
            val r = radii[i]
            if (done.isEmpty()) { placed[i] = P(0f, 0f, r); done += placed[i]!!; continue }
            var t = 1f
            while (true) {
                val a = t * 0.9f
                val d = 10f * t
                val x = cos(a) * d
                val y = sin(a) * d
                if (done.all { hypot(it.x - x, it.y - y) >= it.r + r + 30f }) { placed[i] = P(x, y, r); done += placed[i]!!; break }
                t += 0.35f
            }
        }
        return graph.galaxies.mapIndexed { i, g ->
            val p = placed[i]!!
            val name = if (g.isField) "" else (g.core ?: g.blocks.firstOrNull())?.let { "${it.keyword} ${it.title}" }.orEmpty()
            GalaxyPlace(g.index, g.isField, p.x, p.y, p.r, name)
        }
    }

    /** 시간 t(초)의 구름 가운데. */
    fun cloudCenter(galaxy: Int, cloud: Int, t: Float): Pair<Float, Float> {
        val g = galaxies[galaxy]
        val c = clouds[galaxy][cloud]
        val a = c.ringAngle + t * 2 * PI.toFloat() / cloudPeriod
        return (g.x + cos(a) * c.ringRadius) to (g.y + sin(a) * c.ringRadius)
    }

    /** 시간 t(초)의 블록 자리. 껍질이 통째로 돈다(한 바퀴 shellPeriod × n 초). */
    fun position(id: String, t: Float): Pair<Float, Float>? {
        // 같은 기록으로 접힌 기록은 대표 점 자리(2026-11-15).
        val p = blocks[id] ?: blocks[graph.repOf(id)] ?: return null
        // 궤도 배치: 상위 기록의 지금 자리 둘레를 돈다. 깊을수록 천천히, 먼지는 20초에 한 바퀴.
        val (cx, cy) = if (p.parent != null) position(p.parent, t) ?: return null else cloudCenter(p.galaxy, p.cloud, t)
        val period = when {
            p.parent != null && p.dust -> 20f
            p.parent != null -> shellPeriod * p.shell * (1f + 0.6f * (p.depth - 1))
            else -> shellPeriod * p.shell
        }
        val a = p.baseAngle + t * 2 * PI.toFloat() / period
        return (cx + cos(a) * p.orbit) to (cy + sin(a) * p.orbit)
    }

    companion object {
        /** 궤도로 그리는 깊이(핵의 하위 1 · 손자 2). 더 깊으면 손자 곁 먼지(2026-11-16, 3에서 줄임). 손자부터는 가까이 확대했을 때만 보인다. */
        const val ORBIT_DEPTH = 2
    }

    /** 모든 은하를 감싸는 사각형(전체 보기). */
    fun bounds(): FloatArray {
        if (galaxies.isEmpty()) return floatArrayOf(-40f, -40f, 40f, 40f)
        return floatArrayOf(
            galaxies.minOf { it.x - it.radius }, galaxies.minOf { it.y - it.radius },
            galaxies.maxOf { it.x + it.radius }, galaxies.maxOf { it.y + it.radius },
        )
    }
}
