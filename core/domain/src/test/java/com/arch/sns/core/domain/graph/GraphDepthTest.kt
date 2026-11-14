package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GraphDepthTest {
    // b1 › b2 › … › b7
    private val chain = (1..7).map { GraphBlock("b$it", "k", "t$it", parentId = if (it == 1) null else "b${it - 1}") }
    private val graph = ConnectionGraph(chain + GraphBlock("x", "k", "x") + GraphBlock("y", "k", "y", parentId = "x"))

    @Test
    fun depthAndLimit() {
        assertEquals(1, GraphDepth.depthUnder(graph, null))
        assertEquals(2, GraphDepth.depthUnder(graph, "b1"))
        assertEquals(8, GraphDepth.depthUnder(graph, "b7"))
        assertFalse(GraphDepth.tooDeep(graph, "new", "b7")) // 8단계는 된다
        val deeper = ConnectionGraph(chain + GraphBlock("b8", "k", "t8", parentId = "b7"))
        assertTrue(GraphDepth.tooDeep(deeper, "new", "b8")) // 9단계는 안 된다
    }

    @Test
    fun movingCarriesChildren() {
        assertEquals(2, GraphDepth.heightOf(graph, "x"))
        assertFalse(GraphDepth.tooDeep(graph, "x", "b6")) // x(7) › y(8)
        assertTrue(GraphDepth.tooDeep(graph, "x", "b7")) // x(8) › y(9)
    }
}
