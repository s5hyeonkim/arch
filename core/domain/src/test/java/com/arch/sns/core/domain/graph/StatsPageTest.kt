package com.arch.sns.core.domain.graph

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsPageTest {
    private val zone = ZoneId.of("Asia/Seoul")
    private fun at(y: Int, m: Int, d: Int, h: Int = 12) = LocalDate.of(y, m, d).atTime(h, 0).atZone(zone).toInstant().toEpochMilli()

    private val trip = GraphBlock(id = "trip", keyword = "여행", title = "2025 서울", createdAt = at(2025, 4, 3))
    private fun kid(id: String, kw: String, title: String, t: Long, vararg f: Map<String, Any?>) =
        GraphBlock(id = id, keyword = kw, title = title, parentId = "trip", createdAt = t, wire = f.toList())

    private val stay = kid("s", "숙박", "종로 한옥스테이", at(2025, 4, 3), GraphWire.field("이름", "text", "종로 한옥스테이"), GraphWire.moneyField("숙박비", "KRW", 240000.0), GraphWire.field("박", "number", 2))
    private val meal1 = kid("m1", "식사", "광장시장 빈대떡", at(2025, 4, 3, 19), GraphWire.field("이름", "text", "순희네 빈대떡"), GraphWire.field("메뉴", "items", listOf("빈대떡", "막걸리")), GraphWire.moneyField("금액", "KRW", 18000.0))
    private val meal2 = kid("m2", "식사", "광장시장 빈대떡", at(2025, 4, 5), GraphWire.field("이름", "text", "순희네 빈대떡"), GraphWire.field("메뉴", "items", listOf("빈대떡")), GraphWire.moneyField("금액", "KRW", 22000.0))
    private val gate = kid("g", "입장", "경복궁", at(2025, 4, 4), GraphWire.field("이름", "text", "경복궁"), GraphWire.moneyField("입장료", "KRW", 6000.0), GraphWire.field("인원", "number", 2))
    private val yen = kid("y", "식사", "편의점", at(2025, 4, 4), GraphWire.moneyField("금액", "JPY", 500.0))
    private val graph = ConnectionGraph(listOf(trip, stay, meal1, meal2, gate, yen))

    @Test
    fun scopesOfParentAndRecord() {
        assertEquals(listOf(StatsScope.Children), StatsPage.scopes(graph, trip))
        // 빈대떡은 같은 기록이 있고, 식사에 타이틀이 셋.
        assertEquals(listOf(StatsScope.Same, StatsScope.Kind), StatsPage.scopes(graph, meal1))
        assertEquals(5, StatsPage.records(graph, trip, StatsScope.Children).size)
    }

    @Test
    fun spendSumsEveryMoneyField() {
        val s = StatsPage.spend(StatsPage.records(graph, trip, StatsScope.Children), zone)
        assertEquals("원", s.unit)
        assertEquals(286000.0, s.total, 0.1)
        assertEquals(listOf(Money("JPY", "엔", 500.0)), s.others)
        val kw = s.byKeyword.associateBy { it.keyword }
        assertEquals(listOf("숙박", "식사", "입장"), s.byKeyword.map { it.keyword })
        assertEquals(120000.0, kw.getValue("숙박").total / kw.getValue("숙박").nights, 0.1)
        assertEquals(3000.0, kw.getValue("입장").total / kw.getValue("입장").people, 0.1)
        assertEquals("빈대떡" to 2, kw.getValue("식사").topMenu)
        assertEquals(3, s.byDay.size)
        assertEquals(258000.0, s.byDay.first().total, 0.1)
        assertEquals("종로 한옥스테이", s.places.first().name)
        assertEquals(2, s.places.first { it.name == "순희네 빈대떡" }.count)
    }

    @Test
    fun periodsAndPrevious() {
        val recs = StatsPage.records(graph, trip, StatsScope.Children)
        val all = StatsPage.range(recs, StatsPeriod.All, at(2026, 11, 11), zone = zone)
        assertEquals(3, all.days)
        val m1 = StatsPage.range(recs, StatsPeriod.M1, at(2025, 4, 5), zone = zone)
        assertEquals(30, m1.days)
        assertEquals(5, StatsPage.inRange(recs, m1).size)
        val p = StatsPage.previous(m1)
        assertEquals(m1.from - 1, p.to)
        assertEquals(0, StatsPage.inRange(recs, p).size)
        val custom = StatsPage.range(recs, StatsPeriod.Custom, 0L, StatsRange(at(2025, 4, 4, 0), at(2025, 4, 4, 0)), zone)
        assertEquals(2, StatsPage.inRange(recs, custom).size)
    }

    @Test
    fun titleRankingAndCompare() {
        val meals = StatsPage.records(graph, meal1, StatsScope.Kind)
        val rank = StatsPage.titleRanking(meals)
        assertEquals("광장시장 빈대떡", rank.first().title)
        assertEquals(2, rank.first().count)
        val keys = StatsPage.numericKeys(meals)
        assertEquals(listOf("금액" to "원", "금액" to "엔"), keys.map { it.key to it.unit })
        val rows = StatsPage.compare(meals, keys.first())
        assertEquals(1, rows.size)
        assertEquals(20000.0, rows.first().average, 0.1)
        assertEquals(18000.0, rows.first().min, 0.1)
        assertEquals(40000.0, rows.first().total, 0.1)
    }

    @Test
    fun regions() {
        fun place(id: String, area: String?, addr: String? = null) = GraphBlock(
            id = id, keyword = "맛집", title = id,
            wire = listOf(GraphWire.field("장소", "place", buildMap<String, Any?> { put("name", id); area?.let { put("area", it) }; addr?.let { put("address", it) } })),
        )
        val a = place("a", "서울 종로구 계동")
        val b = place("b", "서울 중구 명동")
        val c = place("c", null, "부산 해운대구 우동 1")
        val d = GraphBlock(id = "d", keyword = "맛집", title = "d", wire = listOf(GraphWire.field("주소", "text", "서울 종로구 사직로 161")))
        val e = place("e", null)
        val all = listOf(a, b, c, d, e)
        assertEquals(StatsPage.Region("서울", "종로구"), StatsPage.regionOf(a))
        assertEquals(StatsPage.Region("부산", "해운대구"), StatsPage.regionOf(c))
        assertNull(StatsPage.regionOf(e))
        assertEquals(listOf("서울" to 3, "부산" to 1), StatsPage.cities(all).map { it.name to it.count })
        assertEquals(listOf("종로구" to 2, "중구" to 1), StatsPage.districts(all, "서울").map { it.name to it.count })
        assertEquals(listOf("a", "d"), StatsPage.inRegion(all, "서울", "종로구").map { it.id })
        assertEquals(5, StatsPage.inRegion(all, null).size)
    }

    @Test
    fun singleRecordStatsForPage() {
        assertNull(RecordStats.of(listOf(meal1)))
        assertTrue(RecordStats.of(listOf(meal1), minCount = 1)!!.count == 1)
    }
}
