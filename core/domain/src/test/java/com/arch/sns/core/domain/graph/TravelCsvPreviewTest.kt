package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 여행 CSV처럼 형제(종로·마포)가 잎보다 먼저 나와도, 미리보기는 부모 바로 아래 자식 순.
 * (파일 순서 그대로 들여쓰면 마포 아래 종로 잎처럼 보인다.)
 */
class TravelCsvPreviewTest {
    @Test
    fun previewNestsChildrenUnderEachParent() {
        val csv = """
            @국내여행,@지역,@맛집,@숙박,@명소
            서울,,,,
            서울,종로,,,
            서울,마포,,,
            서울,종로,,북촌,
            서울,종로,빈대떡,,
            서울,종로,,,경복궁
            서울,마포,칼국수,,
            서울,마포,,,숲길
        """.trimIndent()
        val p = CsvImport.preview(CsvImport.read(csv), emptyList())
        assertEquals(
            listOf("서울", "종로", "북촌", "빈대떡", "경복궁", "마포", "칼국수", "숲길"),
            p.lines.map { it.title },
        )
        assertEquals(listOf(0, 1, 2, 2, 2, 1, 2, 2), p.lines.map { it.depth })
        assertTrue(p.lines.indexOfFirst { it.title == "종로" } < p.lines.indexOfFirst { it.title == "마포" })
        assertTrue(p.lines.indexOfFirst { it.title == "경복궁" } < p.lines.indexOfFirst { it.title == "마포" })
    }
}
