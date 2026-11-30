package com.arch.sns.core.domain.graph.stats

import org.junit.Assert.assertEquals
import org.junit.Test

class StatsPrefsLinesTest {
    @Test fun hideAndShowLinesPerKeyword() {
        val p = StatsPrefs(hidden = listOf("1박 숙박비"))
            .hideLine("서울", "가격").hideLine("서울", "점수").hideLine("부산", "가격")
        assertEquals(listOf("가격", "점수"), p.hiddenLines("서울"))
        assertEquals(listOf("가격"), p.hiddenLines("부산"))
        assertEquals(listOf("점수"), p.showLine("서울", "가격").hiddenLines("서울"))
        // 예전 "자세히" 이름은 그대로 남는다.
        assertEquals("1박 숙박비", p.showLine("서울", "가격").hidden.first())
    }

    @Test fun survivesWire() {
        val p = StatsPrefs().hideLine("서울", "가격")
        assertEquals(listOf("가격"), StatsPrefs.fromWire(null, null, p.hidden).hiddenLines("서울"))
    }
}
