package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Test

class OrbitSortTest {
    private fun g(id: String, kw: String, title: String, at: Long) = RecordPath.Group(listOf(GraphBlock(id = id, keyword = kw, title = title)), at)
    private val items = listOf(g("a", "카페", "다방", 3), g("b", "맛집", "가게", 1), g("c", "맛집", "나루", 5), g("d", "명소", "궁", 2))

    @Test fun orders() {
        assertEquals(listOf(0, 1, 2, 3), OrbitSort.Manual.order(items))
        assertEquals(listOf(1, 2, 0, 3), OrbitSort.Kind.order(items))
        assertEquals(listOf(1, 3, 2, 0), OrbitSort.Name.order(items))
        assertEquals(listOf(2, 0, 3, 1), OrbitSort.Recent.order(items))
        assertEquals(listOf(0, 2, 3, 1), OrbitSort.Name.order(items, reverse = true))
        assertEquals("↑", OrbitSort.Name.arrow(false)); assertEquals("↓", OrbitSort.Name.arrow(true))
        assertEquals("↓", OrbitSort.Recent.arrow(false))
    }

    @Test fun menuHasNoManual() {
        assertEquals(listOf(OrbitSort.Kind, OrbitSort.Name, OrbitSort.Recent), OrbitSort.choices)
    }
}
