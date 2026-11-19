package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceMapTest {
    private fun b(id: String, x: Double?, y: Double?) = GraphBlock(
        id, "맛집", id,
        wire = listOf(GraphWire.field("장소", "place", buildMap { put("name", "곳$id"); x?.let { put("x", it) }; y?.let { put("y", it) } })),
    )

    @Test
    fun spotNeedsCoordinates() {
        assertEquals("곳a", PlaceMap.spotOf(b("a", 126.99, 37.57))!!.name)
        assertNull(PlaceMap.spotOf(b("n", null, null)))
    }

    @Test
    fun placesFitUnitSquareNorthUp() {
        val spots = listOf(b("w", 126.98, 37.57), b("e", 127.00, 37.57), b("n", 126.99, 37.59)).map { PlaceMap.spotOf(it)!! }
        val p = PlaceMap.place(spots).associateBy { it.spot.block.id }
        assertTrue(p.values.all { it.x in 0f..1f && it.y in 0f..1f })
        assertTrue(p.getValue("w").x < p.getValue("e").x)
        assertTrue(p.getValue("n").y < p.getValue("w").y)
        assertEquals(0.5f, PlaceMap.place(spots.take(1)).single().x, 0.0001f)
    }
}
