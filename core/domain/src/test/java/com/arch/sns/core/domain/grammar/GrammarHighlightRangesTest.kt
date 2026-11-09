package com.arch.sns.core.domain.grammar

import org.junit.Assert.assertTrue
import org.junit.Test

/** 하이라이트용 줄 구간이 parse 결과와 맞는지. */
class GrammarHighlightRangesTest {
    @Test
    fun blockAndLinkOccupyExpectedLines() {
        val body = """
            서문
            @시음 글렌
            #바틀명:텍스트 글렌
            @방문 메이저바
            #점수:점수(5) 4.5

            맺음
        """.trimIndent() + "\n"
        val segs = Grammar.parse(body)
        val block = segs.filterIsInstance<Segment.Block>().first()
        assertTrue(block.startLine >= 1)
        assertTrue(block.endLine > block.startLine)
        val link = block.links.first()
        assertTrue(link.line > block.startLine)
        assertTrue(link.line < block.endLine)
    }
}
