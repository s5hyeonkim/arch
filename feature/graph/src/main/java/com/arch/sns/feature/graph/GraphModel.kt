package com.arch.sns.feature.graph

import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.KeywordColors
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
    private val palette = listOf(
        Color(0xFFF2A98E), Color(0xFFB7A6F0), Color(0xFFE8C77A), Color(0xFF8FD3AE), Color(0xFF86C2F2),
        Color(0xFFF29BB8), Color(0xFFC6E27E), Color(0xFFF3CF9E), Color(0xFF9FE0DA), Color(0xFFD7B3F2),
    )

    /**
     * 내가 고른 종류 색(종류 → 차례 번호, 2026-11-10). 화면 입구의 뷰모델이 저장소에서 받아 넣는다.
     * Compose 상태라 바뀌면 그 색을 읽은 화면이 다시 그려진다.
     */
    var assigned: Map<String, Int> by mutableStateOf(emptyMap())

    /** 키워드마다 늘 같은 색(어느 은하에 있든 같다). 고른 색이 있으면 그 색, 없으면 이름으로 정한 색. */
    fun keyword(keyword: String): Color =
        if (keyword.isBlank()) fallback else palette[KeywordColors.indexOf(keyword, assigned)]

    /** 차례 번호의 색(색 고르기 판). */
    fun swatch(index: Int): Color = palette[index.coerceIn(0, palette.size - 1)]
}

/** 원자 보기의 전자 하나(칸). 링크 칸이면 [targets]가 있다. */
data class Electron(
    val key: String,
    val text: String,
    val targets: List<GraphBlock> = emptyList(),
    val row: Int? = null,
    val bad: Boolean = false,
    val unverified: Boolean = false,
) {
    val isLink: Boolean get() = targets.isNotEmpty()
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
        for (f in core.fields) electrons += Electron(f.key, f.text)
    }
    electrons.forEachIndexed { ei, e -> for (t in e.targets) outers += Outer(t, OuterKind.Link, "#${e.key} · ${t.keyword}", ei) }
    for (c in graph.children[core.id].orEmpty()) outers += Outer(c, OuterKind.Child, "하위 · ${c.keyword}")
    return Atom(core, electrons, outers.distinctBy { it.block.id to it.kind })
}

private fun refText(targets: List<GraphBlock>): String =
    "@${targets[0].keyword} ${targets[0].title}" + if (targets.size > 1) " 외 ${targets.size - 1}" else ""

/** 아래 표시줄: 원자 보기의 상위(맨 위까지 단계)·하위(아래 전체)·링크(이 블록이 링크한 수). */
fun atomCounts(graph: ConnectionGraph, core: GraphBlock): Triple<Int, Int, Int> =
    Triple(graph.ancestors(core).size, graph.descendantCount(core), graph.linkTargets(core).size)
