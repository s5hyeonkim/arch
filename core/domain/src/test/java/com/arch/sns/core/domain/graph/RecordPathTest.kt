package com.arch.sns.core.domain.graph

import com.arch.sns.core.domain.graph.stats.PathStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordPathTest {
    private val day = 86_400_000L

    private fun b(
        id: String, kw: String, title: String, parent: String? = null, at: Long = 0, links: List<GraphLink> = emptyList(),
        wire: List<Map<String, Any?>> = emptyList(),
    ) = GraphBlock(id, kw, title, parentId = parent, createdAt = at, updatedAt = at, links = links, wire = wire)

    private fun money(v: Int) = GraphWire.field("가격", "money", v)
    private fun score(v: Int) = GraphWire.field("점수", "score", v)
    private fun menu(vararg v: String) = GraphWire.field("메뉴", "items", v.toList())
    private fun again(v: Boolean) = GraphWire.field("재방문", "check", v)
    private fun place(v: String) = GraphWire.field("장소", "place", mapOf("name" to v))

    /** 서울 › 종로 › 맛집 넷(빈대떡은 두 번), 숙박 하나. 경복궁이 빈대떡을 링크. */
    private val g = ConnectionGraph(
        listOf(
            b("seoul", "국내여행", "서울", at = 1 * day),
            b("busan", "국내여행", "부산", at = 2 * day),
            b("jongno", "지역", "종로", parent = "seoul", at = 3 * day),
            b("bin1", "맛집", "광장시장 빈대떡", parent = "jongno", at = 4 * day, wire = listOf(menu("녹두 빈대떡"), money(12000), score(4), again(false), place("광장시장"))),
            b("sam", "맛집", "토속촌 삼계탕", parent = "jongno", at = 5 * day, wire = listOf(menu("삼계탕"), money(20000), score(4), again(true))),
            b("seol", "맛집", "이문설농탕", parent = "jongno", at = 6 * day, wire = listOf(menu("설렁탕"), money(12000), score(3), again(true))),
            b("bin2", "맛집", "광장시장 빈대떡", parent = "jongno", at = 9 * day, wire = listOf(menu("녹두 빈대떡"), money(15000), score(5), again(true), place("광장시장"))),
            b("stay", "숙박", "북촌한옥스테이", parent = "jongno", at = 7 * day),
            b("palace", "명소", "경복궁", parent = "jongno", at = 8 * day, links = listOf(GraphLink("근처 맛집", listOf("bin2")))),
        ),
    )
    private fun id(x: String) = g.byId.getValue(x)

    @Test
    fun rootsRecentAndChildrenFoldSameRecords() {
        assertEquals(listOf("busan", "seoul"), RecordPath.roots(g).map { it.id })
        // 빈대떡 두 회차는 한 묶음(가장 최근 bin2), 최근 고친 순.
        assertEquals(listOf("bin2", "palace", "stay"), RecordPath.recent(g).map { it.id })
        val kids = RecordPath.children(g, id("jongno"))
        assertEquals(listOf("bin2", "palace", "stay", "seol", "sam"), kids.map { it.id })
        assertEquals(listOf("bin1", "bin2"), kids.first().instances.map { it.id })
        assertEquals(listOf("seoul", "jongno", "bin2"), RecordPath.path(g, id("bin2")).map { it.id })
    }

    @Test
    fun notesHeadQuickAndSearch() {
        // 들어오는 링크는 어느 회차로 와도 묶음에 붙고, 방향 없이 이름과 기록.
        assertEquals(listOf("근처 맛집" to "palace"), RecordPath.notes(g, id("bin1")).map { it.key to it.block.id })
        assertEquals(listOf("근처 맛집" to "bin2"), RecordPath.notes(g, id("palace")).map { it.key to it.block.id })
        assertEquals(RecordPath.Head(9, 6), RecordPath.head(g, now = 10 * day))
        assertEquals(listOf("맛집", "국내여행", "명소", "숙박"), RecordPath.quickKeywords(g))
        assertEquals(listOf("bin2"), RecordPath.search(g, "빈대떡").map { it.id })
    }

    @Test
    fun movedOrderStaysAndNewOnesGoLast() {
        val kids = RecordPath.children(g, id("jongno"))
        assertEquals(listOf("bin2", "palace", "stay", "seol", "sam"), kids.map { it.id })
        // 빈대떡의 열쇠는 첫 회차(bin1): 새 회차가 생겨도 자리가 그대로
        assertEquals("bin1", kids.first().key)
        val order = RecordPath.moved(kids, 0, 3) // 빈대떡을 넷째로
        assertEquals(listOf("palace", "stay", "seol", "bin2", "sam"), RecordPath.children(g, id("jongno"), order).map { it.id })
        // 차례에 없는 것은 뒤로
        assertEquals(listOf("seol", "bin2", "palace", "stay", "sam"), RecordPath.children(g, id("jongno"), listOf("seol")).map { it.id })
    }

    @Test
    fun subtreeIsDeepestFirst() {
        val ids = RecordPath.subtree(g, id("seoul")).map { it.id }
        assertEquals("seoul", ids.last())
        assertEquals(9 - 1, ids.size) // 부산만 빠진다
        assertEquals(listOf("bin1", "bin2"), RecordPath.subtree(g, id("bin2"), allInstances = true).map { it.id }.sorted())
    }

    @Test
    fun parentHintsFollowTheKeyword() {
        // 맛집은 늘 종로 아래: 종로가 먼저. 숙박도 종로 아래.
        assertEquals(listOf("jongno"), RecordPath.parentHints(g, "맛집").map { it.id })
        // 지역은 서울 아래: 서울, 그다음 같은 분류(국내여행)의 부산
        assertEquals(listOf("seoul", "busan"), RecordPath.parentHints(g, "지역").map { it.id })
        assertEquals(emptyList<String>(), RecordPath.parentHints(g, "처음보는분류").map { it.id })
        // 많이 둔 상위보다 최근에 둔 상위가 먼저
        val g2 = ConnectionGraph(
            listOf(
                b("a", "지역", "종로", at = 1), b("bb", "지역", "성수", at = 2),
                b("m1", "맛집", "가", parent = "a", at = 3), b("m2", "맛집", "나", parent = "a", at = 4),
                b("m3", "맛집", "다", parent = "bb", at = 9),
            ),
        )
        assertEquals(listOf("bb", "a"), RecordPath.parentHints(g2, "맛집").map { it.id })
    }

    @Test
    fun orbitIsAStraightListAndAddOnlyWhenEmpty() {
        assertEquals(listOf(0 to 0, 1 to 1, 2 to 2), RecordPath.visible(3, 0))
        assertEquals(listOf(0 to 0, 1 to 1, 2 to 2), RecordPath.visible(6, 0))
        assertEquals(listOf(-2 to 3, -1 to 4, 0 to 5), RecordPath.visible(6, 5))
        val slots = RecordPath.slots(RecordPath.children(g, id("jongno")))
        assertTrue(slots.none { it == RecordPath.Slot.Add })
        assertEquals(listOf(RecordPath.Slot.Add), RecordPath.slots(emptyList()))
    }

    @Test
    fun childCardsSpeakInSentencesAndRankTopFive() {
        val cards = PathStats.childCards(g, id("jongno"))
        assertEquals(listOf("맛집" to 4, "숙박" to 1, "명소" to 1), cards.map { it.keyword to it.count })
        assertEquals("북촌한옥스테이", cards[1].singleTitle)
        val lines = cards.first().lines.associateBy { it.key }
        assertEquals("자주 작성된 건 녹두 빈대떡입니다.", lines.getValue("메뉴").sentence)
        assertEquals("2회 / 50%", lines.getValue("메뉴").note)
        val price = lines.getValue("가격")
        assertEquals("총 합계는 59,000원, 평균은 14,750원입니다.", price.sentence)
        assertEquals(4, price.compared)
        // 같은 기록은 막대 하나(최근 회차 15,000원), 큰 값부터.
        assertEquals(listOf("토속촌 삼계탕" to "20,000원", "광장시장 빈대떡" to "15,000원", "이문설농탕" to "12,000원"), price.bars.map { it.title to it.text })
        assertEquals("평균은 4점입니다.", lines.getValue("점수").sentence)
        // 평균과 비율은 그 항목이 있는 기록끼리만: 장소는 둘에만 있다.
        val where = lines.getValue("장소")
        assertEquals(2, where.compared)
        assertEquals("2회 / 100%", where.note)
        assertEquals("네인 기록은 4개 중 3개입니다.", lines.getValue("재방문").sentence)
    }

    @Test
    fun thisRecordComparesWithSiblingsAndLastTime() {
        val card = PathStats.compare(g, id("bin2"))
        assertEquals("종로 맛집", card.where)
        assertEquals(3, card.siblings)
        val rows = card.lines.associateBy { it.key }
        val price = rows.getValue("가격")
        assertEquals("15,000원", price.valueText)
        assertEquals("종로 맛집 평균보다 667원 낮아요", price.compare)
        assertEquals(-1, price.direction)
        assertEquals("지난번 12,000원에서 3,000원 올랐어요", price.previous)
        assertEquals("종로 맛집 3개 중 1위", rows.getValue("점수").compare)
        assertEquals("종로 맛집 3개 중 3개가 네", rows.getValue("재방문").compare)
        assertEquals("지난번에는 아니요", rows.getValue("재방문").previous)
        assertTrue("메뉴" !in rows)
        assertEquals("종로는", PathStats.josa("종로", "은", "는"))
        assertEquals("가격은", PathStats.josa("가격", "은", "는"))
    }
}
