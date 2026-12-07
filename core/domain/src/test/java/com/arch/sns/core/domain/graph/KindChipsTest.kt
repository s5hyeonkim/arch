package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Test

class KindChipsTest {
    private fun g(id: String, kw: String) = RecordPath.Group(listOf(GraphBlock(id = id, keyword = kw, title = id)), 0L)

    @Test fun chips_countThenFirstSeen() {
        val items = listOf(g("a", "카페"), g("b", "맛집"), g("c", "맛집"), g("d", "명소"), g("e", "카페"))
        assertEquals(listOf("카페" to 2, "맛집" to 2, "명소" to 1), KindChips.of(items).map { it.keyword to it.count })
        assertEquals(listOf(1, 2), KindChips.indices(items, "맛집"))
        assertEquals(listOf("a", "e"), KindChips.grouped(items).first().second.map { it.latest.id })
    }
}
