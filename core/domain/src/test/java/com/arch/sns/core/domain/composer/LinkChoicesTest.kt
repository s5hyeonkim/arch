package com.arch.sns.core.domain.composer

import com.arch.sns.core.domain.model.BlockId
import org.junit.Assert.assertEquals
import org.junit.Test

class LinkChoicesTest {
    private fun b(id: String, title: String, parent: String?, parentTitle: String?, no: Int) =
        BlockSummary(BlockId(id), "맛집", title, mine = true, archiveNo = no, parentId = parent, parentTitle = parentTitle)

    @Test
    fun sameRecordsFoldAndSameNamesShowTheirParent() {
        val a = b("a", "광장시장 빈대떡", "jongno", "종로", 1)
        val bb = b("b", "광장시장빈대떡", "jongno", "종로", 2) // 같은 기록, 더 최근
        val c = b("c", "광장시장 빈대떡", "trip", "서울 출장", 3) // 이름만 같음
        val d = b("d", "이문설농탕", "jongno", "종로", 4)
        val folded = LinkChoices.fold(listOf(a, bb, c, d))
        assertEquals(listOf("b", "c", "d"), folded.map { it.id.value })
        assertEquals("종로 > 광장시장빈대떡", LinkChoices.label(folded[0], folded))
        assertEquals("서울 출장 > 광장시장 빈대떡", LinkChoices.label(folded[1], folded))
        assertEquals("이문설농탕", LinkChoices.label(folded[2], folded))
    }
}
