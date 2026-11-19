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
}
