package com.arch.sns.feature.graph

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.designsystem.KeywordPalette
import com.arch.sns.core.domain.graph.GraphBlock

/** 연결 화면 전용 색(디자인 시스템 "연결 화면" 토큰). 바탕·글자는 브랜드 색([ArchColors], 2026-11-12)과 같다. */
object GraphColors {
    // 길 찾기 화면은 스킨에 따라 종이일 수 있다([PathPaint], 2026-11-30). 우주·원자 보기는 늘 밤하늘.
    val canvas get() = if (PathPaint.current.paper) PathPaint.current.bgTop else com.arch.sns.core.designsystem.ArchColors.sky
    val canvasEdge get() = if (PathPaint.current.paper) PathPaint.current.bgTop else com.arch.sns.core.designsystem.ArchColors.skyEdge
    val canvasGlow get() = if (PathPaint.current.paper) PathPaint.current.bgBottom else com.arch.sns.core.designsystem.ArchColors.skyGlow
    val label get() = PathPaint.current.label
    val muted get() = PathPaint.current.muted
    val edge = com.arch.sns.core.designsystem.ArchColors.skyLine
    val fallback = com.arch.sns.core.designsystem.ArchColors.skyFallback
    /**
     * 내가 고른 종류 색(종류 → 차례 번호). 피드와 같은 색표([KeywordPalette], 2026-11-10)에 둔다.
     */
    var assigned: Map<String, Int>
        get() = KeywordPalette.assigned
        set(value) { KeywordPalette.assigned = value }

    /** 키워드마다 늘 같은 색. 피드의 키워드 파스텔과 같은 10색(2026-11-10). */
    fun keyword(keyword: String): Color = if (keyword.isBlank()) fallback else KeywordPalette.color(keyword)

    /** 차례 번호의 색(색 고르기 판). */
    fun swatch(index: Int): Color = KeywordPalette.colors[index.coerceIn(0, KeywordPalette.colors.size - 1)]

    /**
     * 기록 색(12-09): 같은 분류라도 기록마다 다른 색. 구슬·궤도·달력 표시·타임라인 점·우주 별에 쓴다
     * (`@분류` 글자·칩은 [keyword] 그대로). 직접 고른 색([recordAssigned])이 있으면 그것, 없으면 분류·타이틀로 정한 팔레트 색.
     * 같은 기록의 회차는 같은 색.
     */
    var recordAssigned: Map<String, Int> by androidx.compose.runtime.mutableStateOf(emptyMap())

    /** 기록 색 열쇠: `분류|타이틀(띄어쓰기 빼고 소문자)`. 회차가 늘어도 같다. */
    fun recordKey(keyword: String, title: String): String = keyword.trim() + "|" + ConnectionGraph.normalize(title)

    /** 직접 고른 차례 번호. 없으면 null(자동). */
    fun recordPicked(keyword: String, title: String): Int? = recordAssigned[recordKey(keyword, title)]?.takeIf { it in KeywordPalette.colors.indices }

    fun recordIndex(keyword: String, title: String): Int =
        recordPicked(keyword, title) ?: ((recordKey(keyword, title).hashCode() and 0x7fffffff) % KeywordPalette.colors.size)

    fun record(b: GraphBlock): Color = if (b.keyword.isBlank()) fallback else KeywordPalette.colors[recordIndex(b.keyword, b.title)]
}

/** 원자 보기의 전자 하나(칸). 링크 칸이면 [targets]가 있다. */
data class Electron(
    val key: String,
    val text: String,
    val targets: List<GraphBlock> = emptyList(),
    val row: Int? = null,
    val bad: Boolean = false,
    val unverified: Boolean = false,
    /** 누르면 카카오맵으로 가는 칸(주소·장소, 2026-11-11). */
    val mapUrl: String? = null,
) {
    val isLink: Boolean get() = targets.isNotEmpty()
}

/**
 * 기록의 장소 칸에서 카카오맵 주소를 만든다(2026-11-11). 키 "장소"를 먼저 본다.
 * 카카오 장소 id가 있으면 장소 상세, 없으면 주소(또는 이름)로 찾기.
 */
internal fun mapUrlOf(wire: List<Map<String, Any?>>): String? {
    fun kindOf(f: Map<String, Any?>) = (f["type"] as? Map<*, *>)?.get("kind")
    val places = wire.filter { kindOf(it) == "place" }
    val f = places.firstOrNull { (it["key"] as? String)?.trim() == PLACE_KEY } ?: places.firstOrNull()
    val v = f?.get("value") as? Map<*, *>
    if (v == null) {
        val addr = wire.firstOrNull { (it["key"] as? String)?.trim() == "주소" }?.get("value") as? String
        return addr?.takeIf { it.isNotBlank() }?.let { com.arch.sns.core.domain.graph.MapLinks.search(it) }
    }
    // 카카오 id면 카카오 장소, `g:` 구글 id면 구글 지도(2026-11-22).
    (v["kakaoId"] as? String)?.takeIf { it.isNotBlank() }?.let { return com.arch.sns.core.domain.graph.MapLinks.place(it, (v["name"] as? String).orEmpty()) }
    val q = ((v["address"] as? String)?.takeIf { it.isNotBlank() } ?: (v["name"] as? String))?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val x = (v["x"] as? Number)?.toDouble()
    val y = (v["y"] as? Number)?.toDouble()
    return com.arch.sns.core.domain.graph.MapLinks.search(q, if (x != null && y != null) x to y else null)
}

/** 바깥 궤도 종류. [Backlink]는 다른 기록이 이 기록을 가리키는 링크(2026-11-13, 점선·핵 쪽 화살표). */
enum class OuterKind { Parent, Child, Link, Backlink }

/** 바깥 궤도의 블록. 링크면 [electron]에서 곡선이 나간다. */
data class Outer(val block: GraphBlock, val kind: OuterKind, val label: String, val electron: Int? = null)

data class Atom(val core: GraphBlock, val electrons: List<Electron>, val outers: List<Outer>)

/**
 * 원자 보기 모델(명세 "블록 하나 (원자 보기)").
 * 전자 = 칸(상위 칸 제외). 바깥 궤도 = 상위, 하위, 이 블록이 링크한 블록, **이 블록을 링크한 블록**(2026-11-13, 점선).
 * 편집 중이면 편집 칸의 지금 모습으로 그린다.
 */
fun atomOf(state: GraphUiState): Atom? {
    val core = state.focusBlock ?: return null
    val graph = state.graph
    val draft = state.edit?.takeIf { it.blockId == core.id }
    val electrons = mutableListOf<Electron>()
    val outers = mutableListOf<Outer>()
    if (draft != null) {
        val bad = draft.errorKey
        draft.rows.forEachIndexed { i, r ->
            if (r.kind == "parent") {
                r.targets.firstOrNull()?.let { graph.byId[it] }?.let { outers += Outer(it, OuterKind.Parent, "상위  @${it.keyword}") }
                return@forEachIndexed
            }
            if (r.isEmptyPlaceSlot) return@forEachIndexed
            val targets = r.targets.mapNotNull { graph.byId[it] }
            val text = when {
                r.kind == "block" && targets.isNotEmpty() -> refText(targets)
                r.kind == "block" -> r.text.ifBlank { "기록 고르기" }
                r.kind == "check" -> if (com.arch.sns.core.domain.graph.GraphWire.checkOf(r.text)) "☑" else "☐"
                else -> r.text.ifBlank { "값" }
            }
            electrons += Electron(r.key.ifBlank { "키" }, text, targets, i, bad = r.key.isBlank() || (bad != null && bad == r.key.trim()), unverified = r.kind == "block" && targets.isEmpty() && r.text.isNotBlank())
        }
    } else {
        graph.parentOf(core)?.let { outers += Outer(it, OuterKind.Parent, "상위  @${it.keyword}") }
        for (l in core.links) {
            val targets = l.targetIds.mapNotNull { graph.byId[it] }.filter { it.id != core.id }
            electrons += Electron(l.key, if (targets.isNotEmpty()) refText(targets) else l.label, targets, unverified = targets.isEmpty())
        }
        val mapUrl = mapUrlOf(core.wire)
        val placeKeys = core.wire.filter { (it["type"] as? Map<*, *>)?.get("kind") == "place" }.mapNotNull { (it["key"] as? String)?.trim() }.toSet()
        val rows = rowsOf(core)
        for (f in core.fields) {
            val kind = core.wire.firstOrNull { (it["key"] as? String)?.trim() == f.key.trim() }?.let { com.arch.sns.core.domain.graph.GraphWire.kindOf(it) }
            val text = if (kind == "check") {
                if (com.arch.sns.core.domain.graph.GraphWire.checkOf(
                        core.wire.firstOrNull { (it["key"] as? String)?.trim() == f.key.trim() }?.get("value"),
                    )
                ) "☑" else "☐"
            } else f.text
            val ri = rows.indexOfFirst { it.key.trim() == f.key.trim() && it.kind != "parent" && it.kind != "block" }
            electrons += Electron(
                f.key, text,
                mapUrl = mapUrl?.takeIf { f.key.trim() == "주소" || f.key.trim() in placeKeys },
                row = ri.takeIf { it >= 0 },
            )
        }
    }
    // 다른 묶음의 기록이면 이름표 앞에 그 묶음 이름(2026-11-11): 연결 화면에는 묶음 사이 링크를 그리지 않으므로 여기서 알린다.
    electrons.forEachIndexed { ei, e ->
        for (t in e.targets) {
            // 이름표는 묶음(탭) 이름과 타이틀만(2026-11-12): 전자에 이미 #키와 @종류가 적혀 있다. 같은 묶음이면 타이틀만.
            val other = !graph.sameGalaxy(core.id, t.id)
            // 타이틀은 원자 보기가 이름표 아래에 따로 그린다. 그래서 이름표에는 다른 묶음일 때만 "↗ 묶음 이름".
            val label = if (other) groupNameOf(graph, t, state.groupNames)?.let { "↗ $it" }.orEmpty() else ""
            outers += Outer(t, OuterKind.Link, label, ei)
        }
    }
    for (c in graph.children[core.id].orEmpty()) outers += Outer(c, OuterKind.Child, "하위  @${c.keyword}")
    // 가리켜진 링크(2026-11-13): 다른 기록이 이 기록을 가리키면 바깥 궤도에 점선으로. 이름표는 "← 그 링크 칸 이름".
    // 같은 기록(같은 종류·타이틀, 예: 시음 ×2)은 하나로 묶어 최근 것을 두고 "← 시음 2". 이미 다른 자리(상위·하위·링크)에 있는 기록은 뺀다. 8개까지.
    if (draft == null) {
        val shown = outers.map { it.block.id }.toSet()
        graph.linkedFrom[core.id].orEmpty()
            .filter { (b, _) -> b.id != core.id && b.id !in shown }
            .groupBy { (b, k) -> Triple(b.keyword, ConnectionGraph.normalize(b.title), k) }
            .values
            .map { list -> list.maxBy { it.first.createdAt } to list.size }
            .sortedByDescending { it.first.first.createdAt }
            .take(8)
            .forEach { (pair, n) ->
                val (b, k) = pair
                val other = !graph.sameGalaxy(core.id, b.id)
                val group = if (other) groupNameOf(graph, b, state.groupNames)?.let { "  ↗ $it" }.orEmpty() else ""
                outers += Outer(b, OuterKind.Backlink, "← $k" + (if (n > 1) " $n" else "") + group)
            }
    }
    return Atom(core, electrons, outers.distinctBy { it.block.id to it.kind })
}

/** 기록이 든 묶음의 이름(정한 이름, 없으면 최상위 부모의 타이틀). 들판이면 "따로". */
internal fun groupNameOf(graph: ConnectionGraph, b: GraphBlock, names: Map<String, String>): String? {
    val g = graph.galaxyOf[b.id]?.let { graph.galaxies.getOrNull(it) } ?: return null
    if (g.isField) return HOLO
    val head = g.core ?: g.blocks.firstOrNull() ?: return null
    return names[head.id]?.takeIf { it.isNotBlank() } ?: head.title
}

private fun refText(targets: List<GraphBlock>): String =
    "@${targets[0].keyword} ${targets[0].title}" + if (targets.size > 1) " 외 ${targets.size - 1}" else ""

/** 아래 표시줄: 원자 보기의 상위(맨 위까지 단계)·하위(아래 전체)·링크(이 블록이 링크한 수). */
fun atomCounts(graph: ConnectionGraph, core: GraphBlock): Triple<Int, Int, Int> =
    Triple(graph.ancestors(core).size, graph.descendantCount(core), graph.linkTargets(core).size)
