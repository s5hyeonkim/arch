package com.arch.sns.core.domain.graph.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScatterTest {
    @Test fun position_flipsWhenLowerIsBetter() {
        assertEquals(1.0, Scatter.position(10.0, 0.0, 10.0, lowerBetter = false), 1e-9)
        assertEquals(0.0, Scatter.position(10.0, 0.0, 10.0, lowerBetter = true), 1e-9)
        assertEquals(0.5, Scatter.position(3.0, 3.0, 3.0, lowerBetter = true), 1e-9)
    }

    @Test fun initial_usesRememberedAndAvoidsSameAxis() {
        val a = listOf(Scatter.Axis("가격", "money"), Scatter.Axis("맛", "score"), Scatter.Axis("거리", "number"))
        assertEquals("가격" to "맛", Scatter.initial(a, null, null)!!.let { it.first.key to it.second.key })
        assertEquals("거리" to "가격", Scatter.initial(a, "거리", "가격")!!.let { it.first.key to it.second.key })
        assertEquals("맛" to "가격", Scatter.initial(a, "맛", "맛")!!.let { it.first.key to it.second.key })
    }

    @Test fun prefs_scopesRecordThenListThenKeyword() {
        val p = StatsPrefs()
            .hideLine("맛집", StatsPrefs.LOW + "맛")
            .hideLine(StatsPrefs.listScope("맛집", "L"), StatsPrefs.HIGH + "맛")
        val scopes = StatsPrefs.scopes("맛집", "L", "R")
        assertFalse(p.lowerBetter(scopes, "맛", default = false))
        assertTrue(p.lowerBetter(StatsPrefs.scopes("맛집", "other", "R"), "맛", default = false))
        assertTrue(p.lowerBetter(scopes, "가격", default = true))
        val h = StatsPrefs().hideLine(StatsPrefs.recordScope("맛집", "R"), "메모")
        assertEquals(listOf("메모"), h.scopedHidden("맛집", "L", "R"))
        assertEquals(emptyList<String>(), h.scopedHidden("맛집", "L", "R2"))
    }
}
