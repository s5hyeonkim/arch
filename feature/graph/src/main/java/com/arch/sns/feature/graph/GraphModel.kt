package com.arch.sns.feature.graph

import androidx.compose.ui.graphics.Color
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.designsystem.KeywordPalette
import com.arch.sns.core.domain.graph.GraphBlock

/** 연결 화면 전용 색(디자인 시스템 "연결 화면" 토큰). 어두운 캔버스 위에서 읽히게 밝힌 키워드 색. */
object GraphColors {
    val canvas = Color(0xFF0E1426)
    val canvasEdge = Color(0xFF0B1020)
    val canvasGlow = Color(0xFF131B33)
    val label = Color(0xFFE7ECF7)
    val muted = Color(0xFF9AA6C4)
    val edge = Color(0xFFC8D4F0)
    val fallback = Color(0xFFC9D2EA)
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
        return addr?.takeIf { it.isNotBlank() }?.let { "https://map.kakao.com/link/search/" + java.net.URLEncoder.encode(it.trim(), "UTF-8").replace("+", "%20") }
    }
    (v["kakaoId"] as? String)?.takeIf { it.isNotBlank() }?.let { return "https://place.map.kakao.com/$it" }
    val q = ((v["address"] as? String)?.takeIf { it.isNotBlank() } ?: (v["name"] as? String))?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return "https://map.kakao.com/link/search/" + java.net.URLEncoder.encode(q, "UTF-8").replace("+", "%20")
}

enum class OuterKind { Parent, Child, Link }

/** 바깥 궤도의 블록. 링크면 [electron]에서 곡선이 나간다. */
data class Outer(val block: GraphBlock, val kind: OuterKind, val label: String, val electron: Int? = null)

data class Atom(val core: GraphBlock, val electrons: List<Electron>, val outers: List<Outer>)

/**
 * 원자 보기 모델(명세 "블록 하나 (원자 보기)").
 * 전자 = 칸(상위 칸 제외). 바깥 궤도 = 상위, 하위, 이 블록이 링크한 블록. 남이 이 블록을 링크한 것은 그리지 않는다.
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
                r.targets.firstOrNull()?.let { graph.byId[it] }?.let { outers += Outer(it, OuterKind.Parent, "상위 · ${it.keyword}") }
                return@forEachIndexed
            }
            if (r.isEmptyPlaceSlot) return@forEachIndexed
            val targets = r.targets.mapNotNull { graph.byId[it] }
            val text = when {
                r.kind == "block" && targets.isNotEmpty() -> refText(targets)
                r.kind == "block" -> r.text.ifBlank { "기록 고르기" }
                else -> r.text.ifBlank { "값" }
            }
            electrons += Electron(r.key.ifBlank { "키" }, text, targets, i, bad = r.key.isBlank() || (bad != null && bad == r.key.trim()), unverified = r.kind == "block" && targets.isEmpty() && r.text.isNotBlank())
        }
    } else {
        graph.parentOf(core)?.let { outers += Outer(it, OuterKind.Parent, "상위 · ${it.keyword}") }
        for (l in core.links) {
            val targets = l.targetIds.mapNotNull { graph.byId[it] }.filter { it.id != core.id }
            electrons += Electron(l.key, if (targets.isNotEmpty()) refText(targets) else l.label, targets, unverified = targets.isEmpty())
        }
        val mapUrl = mapUrlOf(core.wire)
        val placeKeys = core.wire.filter { (it["type"] as? Map<*, *>)?.get("kind") == "place" }.mapNotNull { (it["key"] as? String)?.trim() }.toSet()
        for (f in core.fields) electrons += Electron(f.key, f.text, mapUrl = mapUrl?.takeIf { f.key.trim() == "주소" || f.key.trim() in placeKeys })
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
    for (c in graph.children[core.id].orEmpty()) outers += Outer(c, OuterKind.Child, "하위 · ${c.keyword}")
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
