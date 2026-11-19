package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScopeFieldsTest {
    private fun block(id: String, parentId: String? = null, wire: List<Map<String, Any?>> = emptyList()) =
        GraphWire.block(
            id,
            mapOf(
                "keyword" to "여행",
                "title" to id,
                "parentId" to parentId,
                "fields" to wire,
            ),
            1L,
            1L,
        )

    @Test
    fun planMove_noConflict_applies() {
        val theme = GraphWire.choiceField("테마", listOf("골목", "야경"), multi = true, subtree = true)
        val from = block("서울", wire = listOf(theme))
        val to = block("조부모")
        val plan = ScopeFields.planMove(from, to, "테마")
        assertNotNull(plan)
        assertFalse(plan!!.needsPick)
        assertEquals("서울", plan.fromId)
        assertEquals("조부모", plan.toId)
        assertEquals("테마", plan.apply!!.fieldOnTarget["key"])
        assertTrue(ScopeFields.isSubtree(plan.apply.fieldOnTarget))
        assertNull(plan.apply.fieldOnTarget["value"])
    }

    @Test
    fun planMove_conflict_needsPick() {
        val moving = GraphWire.choiceField("테마", listOf("A"), subtree = true)
        val existing = GraphWire.choiceField("테마", listOf("B"), subtree = true)
        val from = block("서울", wire = listOf(moving))
        val to = block("상위", wire = listOf(existing))
        val plan = ScopeFields.planMove(from, to, "테마")
        assertTrue(plan!!.needsPick)
        assertNull(plan.apply)
        assertTrue(plan.sameKind)
    }

    @Test
    fun planMove_useMoving() {
        val moving = GraphWire.choiceField("테마", listOf("A"), subtree = true)
        val existing = GraphWire.choiceField("테마", listOf("B"), subtree = true)
        val from = block("서울", wire = listOf(moving))
        val to = block("상위", wire = listOf(existing))
        val plan = ScopeFields.planMove(from, to, "테마", ScopeFields.ConflictPick.UseMoving)
        assertFalse(plan!!.needsPick)
        assertEquals(listOf("A"), GraphWire.optionsOf(plan.apply!!.fieldOnTarget))
    }

    @Test
    fun planMove_useExisting_noApply() {
        val moving = GraphWire.choiceField("테마", listOf("A"), subtree = true)
        val existing = GraphWire.choiceField("테마", listOf("B"), subtree = true)
        val from = block("서울", wire = listOf(moving))
        val to = block("상위", wire = listOf(existing))
        val plan = ScopeFields.planMove(from, to, "테마", ScopeFields.ConflictPick.UseExisting)
        assertNull(plan!!.apply)
    }

    @Test
    fun planMove_renameBoth() {
        val moving = GraphWire.choiceField("테마", listOf("A"), subtree = true)
        val existing = GraphWire.choiceField("테마", listOf("B"), subtree = true)
        val from = block("서울", wire = listOf(moving))
        val to = block("상위", wire = listOf(existing))
        val plan = ScopeFields.planMove(
            from, to, "테마",
            ScopeFields.ConflictPick.RenameBoth,
            renameMoving = "테마2",
        )
        assertEquals("테마2", plan!!.apply!!.fieldOnTarget["key"])
        assertEquals(listOf("A"), GraphWire.optionsOf(plan.apply.fieldOnTarget))
    }

    @Test
    fun planMove_differentKind_renameNotAllowed() {
        val moving = GraphWire.choiceField("테마", listOf("A"), multi = false, subtree = true)
        val existing = GraphWire.choiceField("테마", listOf("B"), multi = true, subtree = true)
        val from = block("서울", wire = listOf(moving))
        val to = block("상위", wire = listOf(existing))
        val ask = ScopeFields.planMove(from, to, "테마")
        assertTrue(ask!!.needsPick)
        assertFalse(ask.sameKind)
        val renamed = ScopeFields.planMove(
            from, to, "테마",
            ScopeFields.ConflictPick.RenameBoth,
            renameMoving = "테마2",
        )
        assertNull(renamed!!.apply)
    }

    @Test
    fun nearestSubtreeDef_walksUp() {
        val theme = GraphWire.choiceField("테마", listOf("골목"), subtree = true)
        val root = block("서울", wire = listOf(theme))
        val day = block("1일차", parentId = "서울")
        val shop = block("맛집", parentId = "1일차")
        val g = ConnectionGraph(listOf(root, day, shop))
        val hit = ScopeFields.nearestSubtreeDef(g, shop, "테마")
        assertEquals("서울", hit!!.first.id)
        assertEquals(listOf("골목"), GraphWire.optionsOf(hit.second))
    }
}
