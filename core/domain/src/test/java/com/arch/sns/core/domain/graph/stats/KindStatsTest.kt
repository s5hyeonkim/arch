package com.arch.sns.core.domain.graph.stats

import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.GraphWire
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 분류 통계(2026-12-08): 분류 기록의 잎 모으기, 상위 이름, 분포 점. */
class KindStatsTest {
    private fun b(id: String, kw: String, title: String, parent: String? = null, vararg f: Map<String, Any?>) =
        GraphBlock(id = id, keyword = kw, title = title, parentId = parent, createdAt = id.hashCode().toLong(), wire = f.toList())

    private val trip = b("trip", "여행", "제주")
    private val day = b("day", "일정", "1일차", "trip")
    private val pork = b("pork", "맛집", "흑돼지집", "day")
    private val noodle = b("noodle", "맛집", "고기국수집", "day")
    private val town = b("town", "동네", "성수")
    private val stew = b("stew", "맛집", "감자탕집", "town", GraphWire.moneyField("가격", "KRW", 11000.0), GraphWire.field("맛", "score", 4))
    private val m1 = b("m1", "냉면", "흑돼지집", "pork", GraphWire.moneyField("가격", "KRW", 9000.0), GraphWire.field("맛", "score", 3))
    private val m2 = b("m2", "오겹살", "흑돼지집", "pork", GraphWire.moneyField("가격", "KRW", 18000.0), GraphWire.field("맛", "score", 5))
    private val m3 = b("m3", "냉면", "고기국수집", "noodle", GraphWire.moneyField("가격", "KRW", 8000.0), GraphWire.field("맛", "score", 5))
    private val graph = ConnectionGraph(listOf(trip, day, pork, noodle, town, stew, m1, m2, m3))

    @Test fun leavesOfKind() {
        // 하위가 있는 맛집은 그 아래 잎(메뉴), 하위가 없는 맛집(감자탕집)은 자기.
        val ids = PathStats.kindLeaves(graph, "맛집").map { it.id }.toSet()
        assertEquals(setOf("m1", "m2", "m3", "stew"), ids)
        // 많은 분류부터: 맛집 3, 냉면 2.
        assertEquals(listOf("맛집", "냉면"), PathStats.kinds(graph).map { it.keyword }.take(2))
    }

    @Test fun cardsGroupByKindAndLabelParents() {
        val cards = PathStats.kindCards(graph, "맛집")
        val noodles = cards.first { it.keyword == "냉면" }
        assertEquals(2, noodles.count)
        val price = noodles.lines.first { it.key == "가격" }
        // 냉면이 두 집에서 왔으니 막대마다 집 이름.
        assertEquals(setOf("흑돼지집", "고기국수집"), price.bars.mapNotNull { it.sub }.toSet())
    }

    @Test fun oneParentNoLabel() {
        assertTrue(PathStats.parentLabels(graph, listOf(m1, m2)).isEmpty())
        assertEquals(mapOf("m1" to "흑돼지집", "m3" to "고기국수집"), PathStats.parentLabels(graph, listOf(m1, m3)))
    }

    @Test fun scatterPointsAcrossFolders() {
        val leaves = listOf(m1, m3, stew)
        val axes = Scatter.axesOf(leaves)
        assertEquals(listOf("가격", "맛"), axes.map { it.key })
        val pts = Scatter.pointsOf(graph, leaves, axes[0], axes[1])
        assertEquals(3, pts.size)
        assertEquals("고기국수집", pts.first { it.id == "m3" }.sub)
    }
}
