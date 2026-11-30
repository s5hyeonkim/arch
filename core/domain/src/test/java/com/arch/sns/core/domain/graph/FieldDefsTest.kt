package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FieldDefsTest {
    private fun block(id: String, parentId: String? = null, wire: List<Map<String, Any?>> = emptyList()) =
        GraphWire.block(id, mapOf("keyword" to "여행", "title" to id, "parentId" to parentId, "fields" to wire), 1L, 1L)

    @Test
    fun newDef_kinds() {
        assertEquals("money", GraphWire.kindOf(FieldDefs.newDef("가격", "money", code = "USD")))
        assertEquals("USD", GraphWire.moneyCode(FieldDefs.newDef("가격", "money", code = "USD")))
        assertEquals(10, GraphWire.typeInt(FieldDefs.newDef("점수", "score", max = 10), "max"))
        val c = FieldDefs.newDef(" 테마 ", "choices", options = listOf("a", "a", " b "), subtree = true)
        assertEquals("테마", c["key"])
        assertEquals(listOf("a", "b"), GraphWire.optionsOf(c))
        assertEquals(true, ScopeFields.isSubtree(c))
        assertNull(c["value"])
    }

    @Test
    fun nameProblem() {
        val wire = listOf(GraphWire.field("메모", "text", null))
        assertEquals("이름을 적어 주세요", FieldDefs.nameProblem(wire, " "))
        assertEquals("같은 이름이 있어요", FieldDefs.nameProblem(wire, "메모"))
        assertNull(FieldDefs.nameProblem(wire, "메모", except = "메모"))
        assertEquals("URL", FieldDefs.nextUrlKey(emptyList()))
        assertEquals("URL2", FieldDefs.nextUrlKey(listOf("URL", "메모")))
        assertEquals("URL3", FieldDefs.nextUrlKey(listOf("URL", "URL2")))
    }

    @Test
    fun editDef_dropsRemovedOptions() {
        val old = GraphWire.choiceField("테마", listOf("a", "b"), multi = true, value = listOf("a", "b"))
        val next = FieldDefs.editDef(old, GraphWire.choiceField("테마", listOf("b", "c"), multi = true))
        assertEquals(listOf("b"), next["value"])
    }

    @Test
    fun summary_choice() {
        val f = GraphWire.choiceField("테마", listOf("1", "2", "3", "4", "5"), multi = true, subtree = true)
        assertEquals("1, 2, 3 외 2개  하위기록도 사용", FieldDefs.summary(f))
        assertEquals("기본 달러", FieldDefs.summary(GraphWire.moneyField("p", "USD", null)))
    }

    @Test
    fun reorder_keepsLinksInPlace() {
        val p = GraphWire.field("여행", "parent", null)
        val a = GraphWire.field("a", "text", null)
        val b = GraphWire.field("b", "text", null)
        val c = GraphWire.field("c", "text", null)
        val out = FieldDefs.reorder(listOf(p, a, b, c), "c", 0)
        assertEquals(listOf("여행", "c", "a", "b"), out.map { it["key"] })
    }

    @Test
    fun inheritedDefs_nearestWins() {
        val top = block("국내", wire = listOf(GraphWire.choiceField("테마", listOf("x"), subtree = true), GraphWire.choiceField("동행", listOf("친구"), subtree = true)))
        val mid = block("서울", "국내", listOf(GraphWire.choiceField("테마", listOf("궁궐"), subtree = true), GraphWire.choiceField("숙소", listOf("한옥"))))
        val g = ConnectionGraph(listOf(top, mid))
        val defs = ScopeFields.inheritedDefs(g, g.byId["서울"])
        assertEquals(listOf("테마", "동행"), defs.map { it.second["key"] })
        assertEquals(listOf("궁궐"), GraphWire.optionsOf(defs[0].second))
    }

    @Test
    fun defFor_childUsesAncestorColors() {
        val top = block("서울", wire = listOf(GraphWire.choiceField("테마", listOf("궁궐"), subtree = true, colors = mapOf("궁궐" to "#D9D2F0"))))
        val kid = block("경복궁", "서울", listOf(GraphWire.field("테마", "choices", listOf("궁궐"))))
        val g = ConnectionGraph(listOf(top, kid))
        val def = ScopeFields.defFor(g.byId["경복궁"]!!, "테마") { g.byId[it] }
        assertEquals("#D9D2F0", GraphWire.optionColor(def!!, "궁궐", 0))
        assertEquals(listOf("궁궐"), ScopeFields.picked(kid.wire[0]))
        assertEquals(listOf("a"), ScopeFields.picked(GraphWire.field("x", "choice", "a")))
    }

    @Test
    fun renameAcross_subtree() {
        val top = block("서울", wire = listOf(GraphWire.choiceField("테마", listOf("궁궐"), subtree = true)))
        val kid = block("경복궁", "서울", listOf(GraphWire.field("테마", "choices", listOf("궁궐"))))
        val other = block("남산", "서울", listOf(GraphWire.field("메모", "text", "x")))
        val g = ConnectionGraph(listOf(top, kid, other))
        val out = ScopeFields.renameAcross(g, g.byId["서울"]!!, "테마", "분위기")
        assertEquals(setOf("서울", "경복궁"), out.keys)
        assertEquals("분위기", out["경복궁"]!![0]["key"])
    }

    @Test
    fun stats_choiceSharesAndFilter() {
        val top = block("서울", wire = listOf(GraphWire.choiceField("테마", listOf("궁궐", "시장"), multi = true, subtree = true, colors = mapOf("궁궐" to "#D9D2F0", "시장" to "#F6D9A8"))))
        val a = block("경복궁", "서울", listOf(GraphWire.field("테마", "choices", listOf("궁궐"))))
        val b = block("창덕궁", "서울", listOf(GraphWire.field("테마", "choices", listOf("궁궐", "시장"))))
        val c = block("광장", "서울", listOf(GraphWire.field("테마", "choices", listOf("시장"))))
        val d = block("남산", "서울", listOf(GraphWire.field("테마", "choices", listOf("궁궐"))))
        val g = ConnectionGraph(listOf(top, a, b, c, d))
        val line = com.arch.sns.core.domain.graph.stats.PathStats.lines(g, listOf(a, b, c, d)).single { it.key == "테마" }
        assertEquals("자주 고른 건 궁궐입니다.", line.sentence)
        assertEquals(listOf("궁궐" to 3, "시장" to 2), line.shares.map { it.name to it.count })
        assertEquals("#D9D2F0", line.shares[0].color)
        val ff = com.arch.sns.core.domain.graph.stats.PathStats.filterFields(g, top)
        assertEquals(listOf("테마"), ff.map { it.key })
        assertEquals(listOf("궁궐", "시장"), ff[0].options.map { it.first })
        val cards = com.arch.sns.core.domain.graph.stats.PathStats.childCards(g, top, filter = com.arch.sns.core.domain.graph.stats.PathStats.Filter("테마", "시장"))
        assertEquals(2, cards.single().count)
    }

    @Test
    fun stats_listFilter() {
        val top = block("책장")
        val a = block("데미안", "책장", listOf(GraphWire.field("장르", "items", listOf("소설", "고전"))))
        val b = block("수레바퀴 아래서", "책장", listOf(GraphWire.field("장르", "items", listOf("소설"))))
        val c = block("월든", "책장", listOf(GraphWire.field("장르", "items", listOf("에세이", "고전"))))
        val g = ConnectionGraph(listOf(top, a, b, c))
        val ff = com.arch.sns.core.domain.graph.stats.PathStats.filterFields(g, top)
        assertEquals(listOf("장르"), ff.map { it.key })
        assertEquals(listOf("고전", "소설", "에세이"), ff[0].options.map { it.first })
        val cards = com.arch.sns.core.domain.graph.stats.PathStats.childCards(g, top, filter = com.arch.sns.core.domain.graph.stats.PathStats.Filter("장르", "고전"))
        assertEquals(2, cards.sumOf { it.count })
    }

    @Test
    fun stats_frequentPlaces() {
        fun pl(name: String) = GraphWire.field("장소", "place", mapOf("name" to name))
        val a = block("a", "top", listOf(pl("광장시장")))
        val b = block("b", "top", listOf(pl("광장시장")))
        val c = block("c", "top", listOf(pl("남산")))
        val line = com.arch.sns.core.domain.graph.stats.PathStats.lines(ConnectionGraph(listOf(block("top"), a, b, c)), listOf(a, b, c)).single { it.key == "장소" }
        assertEquals("자주 방문한 곳은 광장시장입니다.", line.sentence)
        assertEquals(listOf("광장시장" to "2회", "남산" to "1회"), line.bars.map { it.title to it.text })
        assertEquals(null, line.average)
    }

    @Test
    fun stats_crossCategory() {
        fun rec(id: String, kw: String, price: Double, code: String = "KRW") =
            GraphWire.block(id, mapOf("keyword" to kw, "title" to id, "parentId" to "trip", "fields" to listOf(GraphWire.moneyField("가격", code, price))), 1L, 1L)
        val trip = block("trip")
        val list = listOf(
            rec("s1", "숙소", 90000.0), rec("s2", "숙소", 94000.0),
            rec("f1", "맛집", 20000.0), rec("f2", "맛집", 25000.0),
            rec("j", "맛집", 1200.0, "JPY"),
        )
        val g = ConnectionGraph(listOf(trip) + list)
        val ps = com.arch.sns.core.domain.graph.stats.PathStats
        org.junit.Assert.assertTrue(ps.worthOpening(g, trip))
        val card = ps.allCard(g, trip)!!
        val cross = card.lines.first()
        assertEquals("가격(원)", cross.key)
        assertEquals(listOf("숙소", "맛집"), cross.cats.map { it.keyword })
        assertEquals("숙소 평균이 맛집보다 4.1배 높아요.", cross.sentence)
        assertEquals("합계 중 숙소 80%", cross.note)
        // 엔은 맛집에만 있어 견주기 없이 합친 줄로.
        org.junit.Assert.assertTrue(card.lines.any { it.key == "가격(엔)" && it.cats.isEmpty() })
    }
}
