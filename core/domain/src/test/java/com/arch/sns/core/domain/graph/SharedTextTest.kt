package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SharedTextTest {
    @Test
    fun mapShareBecomesTitleLinkMemo() {
        val p = SharedText.parse("[카카오맵] 광장시장\n서울 종로구 창경궁로 88\nhttps://kko.to/abc")
        assertEquals("광장시장", p.title)
        assertEquals("https://kko.to/abc", p.url)
        assertEquals("서울 종로구 창경궁로 88", p.memo)
    }

    @Test
    fun subjectWinsAndBareLinkUsesHost() {
        val a = SharedText.parse("좋은 글 https://www.example.com/a/b", subject = "기사 제목")
        assertEquals("기사 제목", a.title)
        assertEquals("https://www.example.com/a/b", a.url)
        assertEquals("좋은 글", a.memo)
        val b = SharedText.parse("https://www.example.com/x")
        assertEquals("example.com", b.title)
        assertNull(b.memo)
    }

    @Test
    fun plainTextTitleIsCut() {
        val p = SharedText.parse("가".repeat(50) + "\n둘째 줄")
        assertEquals(40, p.title.length)
        assertNull(p.url)
        assertEquals("둘째 줄", p.memo)
    }
}
