package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Test

class RecentWordsTest {
    @Test
    fun newestFirstDedupAndCap() {
        var l = emptyList<String>()
        l = RecentWords.add(l, "빈대떡")
        l = RecentWords.add(l, "  광장   시장 ")
        l = RecentWords.add(l, "빈 대떡")
        assertEquals(listOf("빈 대떡", "광장 시장"), l)
        assertEquals(l, RecentWords.add(l, "   "))
        repeat(10) { l = RecentWords.add(l, "w$it") }
        assertEquals(RecentWords.MAX, l.size)
        assertEquals("w9", l.first())
        assertEquals(l, RecentWords.read(RecentWords.write(l)))
        assertEquals(emptyList<String>(), RecentWords.read(null))
    }
}
