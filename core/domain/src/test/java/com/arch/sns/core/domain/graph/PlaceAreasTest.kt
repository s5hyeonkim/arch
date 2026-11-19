package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaceAreasTest {
    private fun rec(id: String, title: String, area: String?, score: Int? = null, at: Long = 0) = GraphBlock(
        id, "맛집", title, createdAt = at,
        wire = listOfNotNull(
            GraphWire.field("장소", "place", buildMap { put("name", title.take(4)); area?.let { put("area", it) } }),
            score?.let { GraphWire.field("점수", "score", it) },
        ),
    )
    private fun g(vararg b: GraphBlock) = RecordPath.Group(b.toList(), 0)

    private val spots = listOf(
        g(rec("a1", "광장시장 빈대떡", "서울 종로구 예지동", 4, 1), rec("a2", "광장시장 빈대떡", "서울 종로구 예지동", 5, 2)),
        g(rec("b", "토속촌 삼계탕", "서울 종로구 체부동", 4)),
        g(rec("c", "명동교자", "서울 중구 명동2가", 5)),
        g(rec("d", "동네 김밥", null)),
    ).mapNotNull { PlaceAreas.spotOf(it) }

    @Test
    fun guFirstWhenManyAndVisitsOrder() {
        assertEquals(PlaceAreas.Level.District, PlaceAreas.autoLevel(spots))
        assertEquals(listOf(PlaceAreas.Level.District, PlaceAreas.Level.Dong), PlaceAreas.levels(spots))
        val gu = PlaceAreas.areas(spots, PlaceAreas.Level.District)
        assertEquals(listOf("종로구", "중구", PlaceAreas.UNKNOWN), gu.map { it.name })
        assertEquals(3, gu[0].visits)
        val dong = PlaceAreas.areas(spots, PlaceAreas.Level.Dong)
        assertEquals("예지동", dong[0].name)
        assertEquals("종로구", dong[0].parent)
    }

    @Test
    fun rankByVisitsOrScoreOnlyWithField() {
        val jongno = PlaceAreas.areas(spots, PlaceAreas.Level.District)[0]
        assertEquals(listOf("2회", "1회"), PlaceAreas.rank(jongno, PlaceAreas.Metric(null)).map { it.text })
        val m = PlaceAreas.metrics(spots).first { it.key == "점수" }
        assertEquals(listOf("4.5점", "4점"), PlaceAreas.rank(jongno, m).map { it.text })
        val unknown = PlaceAreas.areas(spots, PlaceAreas.Level.District).last()
        assertEquals(emptyList<String>(), PlaceAreas.rank(unknown, m).map { it.text })
        assertNull(PlaceAreas.spotOf(g(GraphBlock("x", "메모", "줄"))))
    }

    @Test
    fun scopeGroupsAcrossInstancesAndGrandchildren() {
        // 서울 두 회차 → 종로(손자) → 맛집. 어느 서울 회차로 봐도 맛집 장소가 나온다.
        val place = GraphWire.field("장소", "place", mapOf("name" to "빈대떡", "area" to "서울 종로구 예지동"))
        val g = ConnectionGraph(
            listOf(
                GraphBlock("seoul1", "국내여행", "서울", createdAt = 1),
                GraphBlock("seoul2", "국내여행", "서울", createdAt = 2),
                GraphBlock("jongno", "지역", "종로", parentId = "seoul1", createdAt = 3),
                GraphBlock("bin", "맛집", "광장시장 빈대떡", parentId = "jongno", createdAt = 4, wire = listOf(place)),
                GraphBlock("note", "메모", "할 일", parentId = "seoul2", createdAt = 5),
            ),
        )
        fun ids(of: String) = PlaceAreas.scopeGroups(g, g.byId.getValue(of)).map { it.id }.sorted()
        // 자기 묶음(seoul2) + 종로(seoul1 아래) + 메모(seoul2 아래) + 손자 맛집.
        assertEquals(listOf("bin", "jongno", "note", "seoul2"), ids("seoul1"))
        assertEquals(listOf("bin", "jongno", "note", "seoul2"), ids("seoul2"))
        assertEquals(true, PlaceAreas.hasPlaces(g, g.byId.getValue("seoul1")))
        assertEquals(listOf("bin"), PlaceAreas.scopeGroups(g, g.byId.getValue("seoul1")).mapNotNull { PlaceAreas.spotOf(it)?.group?.id })
        assertEquals(true, PlaceAreas.hasPlaces(g, null))
    }

    @Test
    fun partsOutsideSeoul() {
        fun p(a: String) = PlaceAreas.parts(a.split(" "))!!
        assertEquals(PlaceAreas.Parts("경기", listOf("성남시", "분당구"), "정자동"), p("경기 성남시 분당구 정자동"))
        assertEquals(PlaceAreas.Parts("강원특별자치도", listOf("강릉시"), "교동"), p("강원특별자치도 강릉시 교동"))
        assertEquals(PlaceAreas.Parts("세종특별자치시", emptyList(), "조치원읍"), p("세종특별자치시 조치원읍"))
        val trip = listOf(
            PlaceAreas.spotOf(g(rec("x", "분당 냉면", "경기 성남시 분당구 정자동")))!!,
            PlaceAreas.spotOf(g(rec("y", "강릉 순두부", "강원특별자치도 강릉시 초당동")))!!,
            PlaceAreas.spotOf(g(rec("z", "강릉 커피", "강원특별자치도 강릉시 안목동")))!!,
        )
        assertEquals(PlaceAreas.Level.Sido, PlaceAreas.autoLevel(trip))
        val d = PlaceAreas.areas(trip, PlaceAreas.Level.District)
        assertEquals(listOf("강릉시", "분당구"), d.map { it.name })
        assertEquals("성남시", d[1].parent)
        assertEquals("강원특별자치도", d[0].parent)
    }
}
