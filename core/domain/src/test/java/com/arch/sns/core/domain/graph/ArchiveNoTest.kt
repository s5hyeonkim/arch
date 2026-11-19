package com.arch.sns.core.domain.graph

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull

class ArchiveNoTest {
    private fun b(id: String, title: String, no: Int?, created: Long, kw: String = "맛집", parent: String? = "p", owner: String = "me") =
        GraphBlock(id, kw, title, parentId = parent, createdAt = created, archiveNo = no, ownerId = owner)

    private val g = ConnectionGraph(
        listOf(
            GraphBlock("p", "지역", "종로", ownerId = "me"),
            b("a", "광장시장 빈대떡", 4, created = 10),
            b("x", "토속촌 삼계탕", 5, created = 20),
            // 같은 기록 2회차: 서버 번호 9, 언제는 더 이른 날로 고쳐도 회차는 만든 순서(번호 순)
            b("a2", "광장시장 빈대떡", 9, created = 5),
            b("y", "이문설농탕", 10, created = 30),
            b("o", "남의 맛집", 6, created = 40, owner = "you"),
        ),
    )

    @Test
    fun sameRecordSharesNumberWithSub() {
        assertEquals("004", ArchiveNo.of(g, g.byId.getValue("a"))!!.text)
        assertEquals("004-2", ArchiveNo.of(g, g.byId.getValue("a2"))!!.text)
        assertEquals("ARCHIVE NO.005", ArchiveNo.label(g, g.byId.getValue("x")))
        assertNull(ArchiveNo.of(g, GraphBlock("n", "맛집", "새것")))
    }

    @Test
    fun neighborsStepByTargetNumberSameOwner() {
        val (prev, next) = ArchiveNo.neighbors(g, g.byId.getValue("x"))
        assertEquals("004", prev!!.no.text)
        assertEquals("010", next!!.no.text)
        // 004의 대상은 가장 최근 회차(created 10인 a: a2는 언제가 더 이름)
        assertEquals("a", prev.block.id)
        val (p2, n2) = ArchiveNo.neighbors(g, g.byId.getValue("a2"))
        assertNull(p2)
        assertEquals("x", n2!!.block.id)
    }
}
