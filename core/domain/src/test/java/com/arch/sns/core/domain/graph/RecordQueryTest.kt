package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class RecordQueryTest {
    private val zone = ZoneId.of("Asia/Seoul")
    private fun at(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()

    private fun b(
        id: String, kw: String, title: String, at: Long = 1, end: Long? = null,
        subtitle: String? = null, body: String? = null, fields: List<GraphField> = emptyList(),
    ) = GraphBlock(id, kw, title, createdAt = at, updatedAt = at, endAt = end, subtitle = subtitle, body = body, fields = fields)

    private val g = ConnectionGraph(
        listOf(
            b("bin", "맛집", "광장시장 빈대떡", at = at(2026, 11, 3), fields = listOf(GraphField("메뉴", "녹두 빈대떡"))),
            b("kyoto", "여행", "교토 사흘", at = at(2026, 4, 2), end = at(2026, 4, 4), subtitle = "벚꽃 끝물", body = "첫날은 비가 와서 철학의 길을 걷다 말고 찻집에 들어갔다."),
            b("tea", "카페", "철학의 길 찻집", at = at(2025, 4, 3)),
            b("sam", "맛집", "토속촌 삼계탕", at = at(2026, 10, 30)),
        ),
    )
    private fun ids(q: String) = RecordPath.search(g, q, zone = zone).map { it.id }

    @Test
    fun bodyAndSubtitleAreSearched() {
        assertEquals(listOf("kyoto"), ids("벚꽃"))
        assertEquals(listOf("kyoto"), ids("비가"))
    }

    @Test
    fun titleRanksAboveBody() {
        // 찻집: 타이틀(tea) > 본문(kyoto).
        assertEquals(listOf("tea", "kyoto"), ids("찻집"))
    }

    @Test
    fun everyWordMustMatchInAnyOrder() {
        assertEquals(listOf("bin"), ids("광장 빈대떡"))
        assertEquals(listOf("bin"), ids("빈대떡 광장"))
        assertTrue(ids("광장 삼계탕").isEmpty())
        // 낱말이 서로 다른 칸에: 타이틀 + 본문.
        assertEquals(listOf("kyoto"), ids("교토 찻집"))
    }

    @Test
    fun atKeywordFilters() {
        assertEquals(listOf("bin", "sam"), ids("@맛집"))
        assertEquals(listOf("bin"), ids("@맛집 녹두"))
        assertTrue(ids("@카페 빈대떡").isEmpty())
    }

    @Test
    fun initialsMatchTitle() {
        assertEquals(listOf("bin"), ids("ㄱㅈㅅㅈ"))
        assertEquals(listOf("sam"), ids("ㅅㄱㅌ"))
    }

    @Test
    fun datesMatchWhenAndPeriod() {
        assertEquals(listOf("sam"), ids("2026.10"))
        assertEquals(listOf("bin"), ids("11월 3일"))
        assertEquals(listOf("bin"), ids("11/3"))
        // 기간 4/2~4/4 안의 날, 다른 해 같은 날(연도 없음)도.
        assertEquals(listOf("kyoto", "tea"), ids("4월 3일"))
        assertEquals(listOf("kyoto"), ids("2026.4.3"))
    }

    @Test
    fun parseKeepsKinds() {
        val p = RecordQuery.parse("@맛집  광장 11월 3일 ㄱㅈ")
        assertEquals(listOf("맛집"), p.keywords)
        assertTrue(p.tokens[1] is RecordQuery.Token.Word)
        assertEquals(RecordQuery.Token.Date("11월3일", null, 11, 3), p.tokens[2])
        assertTrue(p.tokens[3] is RecordQuery.Token.Initials)
        assertTrue(RecordQuery.parse("   ").isEmpty)
    }

    @Test
    fun snippetOnlyForBodyOrSubtitleHits() {
        val kyoto = g.byId.getValue("kyoto")
        val s = RecordQuery.snippet(kyoto, "철학")!!
        assertTrue(s, s.startsWith("…") && s.endsWith("…") && s.contains("철학의 길"))
        assertEquals(listOf("sam"), ids("@맛집 2026.10"))
        assertEquals("벚꽃 끝물", RecordQuery.snippet(kyoto, "벚꽃"))
        assertNull(RecordQuery.snippet(kyoto, "교토"))
        assertNull(RecordQuery.snippet(g.byId.getValue("bin"), "녹두"))
    }
}
