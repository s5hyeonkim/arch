package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GraphWireTest {

    private fun f(key: String, kind: String, value: Any?, extra: Map<String, Any?> = emptyMap()) =
        mapOf("key" to key, "type" to (mapOf("kind" to kind) + extra), "value" to value)

    @Test
    fun readsParentLinksAndFields() {
        val data = mapOf(
            "keyword" to "시음",
            "title" to "라프로익 10",
            "archiveNo" to 3L,
            "fields" to listOf(
                f("위스키", "parent", mapOf("label" to "@위스키 라프로익 10", "blockId" to "w")),
                f("페어링", "block", listOf(mapOf("label" to "@요리 봉골레", "blockId" to "v"), mapOf("label" to "@요리 라구"))),
                f("방문", "block", mapOf("label" to "@방문 증류소", "blockId" to "s")),
                f("노즈", "items", listOf("피트", "바다")),
                f("도수", "percent", 40.0),
                f("점수", "score", 4.5, mapOf("max" to 5L)),
                f("가격", "money", 68000L, mapOf("code" to "KRW")),
                f("곳", "place", mapOf("name" to "성수 바", "kakaoId" to "1")),
            ),
        )
        val b = GraphWire.block("t1", data, 10L, 20L)
        assertEquals("w", b.parentId)
        assertEquals("위스키", b.parentKey)
        assertEquals(listOf("v"), b.links[0].targetIds)
        assertEquals("@요리 봉골레, @요리 라구", b.links[0].label)
        assertEquals(listOf("s"), b.links[1].targetIds)
        assertEquals(
            listOf("피트, 바다", "40%", "4.5 / 5", "68,000원", "성수 바"),
            b.fields.map { it.text },
        )
        assertEquals(3, b.archiveNo)
        assertEquals(8, b.wire.size)
    }

    @Test
    fun parentIdFieldWinsOverValue() {
        val b = GraphWire.block("a", mapOf("parentId" to "p", "fields" to listOf(f("x", "parent", mapOf("label" to "@x", "blockId" to "q")))), 0, 0)
        assertEquals("p", b.parentId)
    }

    @Test
    fun readsPlanStatus() {
        val b = GraphWire.block("a", mapOf("keyword" to "맛집", "title" to "빈대떡", "planStatus" to "held", "subtitle" to " 다음에 "), 0, 0)
        assertEquals(PlanStatus.Held, b.planStatus)
        assertEquals("다음에", b.subtitle)
        assertEquals("옛메모", GraphWire.block("c", mapOf("keyword" to "맛집", "title" to "빈대떡", "planNote" to "옛메모"), 0, 0).subtitle)
        assertEquals(null, GraphWire.block("b", mapOf("keyword" to "맛집", "title" to "빈대떡"), 0, 0).planStatus)
    }

    @Test
    fun withParentRewritesParentField() {
        val day = GraphBlock("d1", "일정", "1일차")
        val food = GraphBlock("f1", "맛집", "빈대떡", parentId = "seoul", wire = listOf(
            GraphWire.parentField("여행", GraphBlock("seoul", "국내여행", "서울")),
            GraphWire.field("메모", "text", "맛있음"),
        ))
        val wire = GraphWire.withParent(food, day)
        assertEquals("parent", GraphWire.kindOf(wire[0]))
        assertEquals("d1", GraphWire.refsOf(wire[0]["value"]).first()["blockId"])
        assertEquals("메모", wire[1]["key"])
        val shown = GraphWire.withWire(food, wire)
        assertEquals("d1", shown.parentId)
    }

    @Test
    fun writesLinkFields() {
        val v = GraphBlock("v", "요리", "봉골레")
        val r = GraphBlock("r", "요리", "라구")
        assertEquals(mapOf("label" to "@요리 봉골레", "blockId" to "v"), GraphWire.linkField("페어링", listOf(v))["value"])
        assertEquals(2, (GraphWire.linkField("페어링", listOf(v, r))["value"] as List<*>).size)
        assertEquals(null, GraphWire.linkField("페어링", emptyList())["value"])
        assertEquals(mapOf("label" to "@요리 x"), GraphWire.linkField("페어링", emptyList(), "@요리 x")["value"])
        assertEquals("parent", (GraphWire.parentField("여행", v)["type"] as Map<*, *>)["kind"])
    }

    @Test
    fun editableValues() {
        assertEquals(listOf("복숭아", "꿀"), GraphWire.valueFromText("items", "복숭아, 꿀, "))
        assertEquals(40.0, GraphWire.valueFromText("percent", "40%"))
        assertEquals(null, GraphWire.valueFromText("number", "많이"))
        assertTrue("text" in GraphWire.editableKinds)
    }

    @Test
    fun moneyKeepsCodeAndDigits() {
        org.junit.Assert.assertEquals(18000.0, GraphWire.moneyFromText("KRW", "18,000"))
        org.junit.Assert.assertNull(GraphWire.moneyFromText("KRW", "180.5"))
        org.junit.Assert.assertEquals(12.5, GraphWire.moneyFromText("USD", "12.50"))
        org.junit.Assert.assertNull(GraphWire.moneyFromText("USD", "12.505"))
        val f = GraphWire.moneyField("가격", "JPY", 1200.0)
        org.junit.Assert.assertEquals("JPY", GraphWire.moneyCode(f))
        org.junit.Assert.assertEquals("1,200엔", GraphWire.valueText(f))
    }

    @Test
    fun dateFromTextNormalizes() {
        org.junit.Assert.assertEquals("2025/04/03", GraphWire.dateFromText("2025.4.3"))
        org.junit.Assert.assertEquals("2025/04/03", GraphWire.dateFromText("2025-04-03"))
        org.junit.Assert.assertEquals("2025/04/03", GraphWire.dateFromText("2025. 4. 3."))
        org.junit.Assert.assertEquals("2025/04/03", GraphWire.dateFromText("20250403"))
        org.junit.Assert.assertNull(GraphWire.dateFromText("2025.2.30"))
        org.junit.Assert.assertEquals("2025/04/03", GraphWire.valueText(GraphWire.field("날짜", "date", "2025/04/03")))
    }
}

class GraphWireCheckTest {
    @org.junit.Test
    fun checkValuesReadAndShow() {
        org.junit.Assert.assertEquals("네", GraphWire.checkText(true))
        org.junit.Assert.assertEquals("아니요", GraphWire.checkText(false))
        org.junit.Assert.assertEquals(true, GraphWire.valueFromText("check", "네"))
        org.junit.Assert.assertEquals(false, GraphWire.valueFromText("check", "아니요"))
        val f = GraphWire.field("NCF", "check", true)
        org.junit.Assert.assertEquals("네", GraphWire.valueText(f))
    }
}
