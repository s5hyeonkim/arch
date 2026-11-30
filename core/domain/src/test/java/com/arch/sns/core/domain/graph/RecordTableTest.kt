package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordTableTest {
    private fun b(id: String, kw: String, title: String, at: Long, vararg wire: Map<String, Any?>) =
        GraphBlock(id, kw, title, parentId = "p", createdAt = at, updatedAt = at, wire = wire.toList())

    @Test
    fun worthOpeningNeedsComparableColumns() {
        val p = GraphBlock("p", "지역", "종로")
        val titles = ConnectionGraph(
            listOf(p, GraphBlock("a", "일정", "1일차", parentId = "p"), GraphBlock("b", "일정", "2일차", parentId = "p")),
        )
        val kids = RecordPath.children(titles, p)
        assertFalse(RecordTable.worthOpening(kids))
        val withFields = ConnectionGraph(
            listOf(p, b("a", "맛집", "빈대떡", 1, GraphWire.field("가격", "money", 12000))),
        )
        assertTrue(RecordTable.worthOpening(RecordPath.children(withFields, p)))
        val selfOnly = RecordPath.groupOf(withFields, withFields.byId.getValue("a"))
        assertTrue(RecordTable.worthOpening(emptyList(), selfOnly))
        assertFalse(RecordTable.worthOpening(emptyList()))
    }

    @Test
    fun oneSheetPerKeywordWithVisitRowsAndSums() {
        val g = ConnectionGraph(
            listOf(
                GraphBlock("p", "지역", "종로"),
                b("bin1", "맛집", "빈대떡", 1, GraphWire.field("가격", "money", 12000), GraphWire.field("점수", "score", 4)),
                b("bin2", "맛집", "빈대떡", 5, GraphWire.field("가격", "money", 15000), GraphWire.field("점수", "score", 5), GraphWire.field("재방문", "check", true)),
                b("sam", "맛집", "삼계탕", 3, GraphWire.field("가격", "money", 20000), GraphWire.field("점수", "score", 4), GraphWire.field("메뉴", "items", listOf("삼계탕"))),
                b("gb", "명소", "경복궁", 4, GraphWire.field("입장료", "money", 3000)),
            ),
        )
        val sheets = RecordTable.sheets(RecordPath.children(g, g.byId.getValue("p")))
        assertEquals(listOf("맛집", "명소"), sheets.map { it.keyword })
        val food = sheets.first()
        assertEquals(listOf("가격", "점수", "재방문", "메뉴"), food.columns.map { it.key })
        // 같은 기록은 회차마다 줄(최근 회차 먼저, 2026-11-19)
        assertEquals(listOf("bin2", "bin1", "sam"), food.rows.map { it.visit.id })
        assertEquals(listOf("빈대떡", "빈대떡", "삼계탕"), food.rows.map { it.visit.title })
        assertEquals("15,000원", food.rows[0].cells[0]?.text)
        assertEquals(true, food.rows[0].cells[2]?.check)
        assertEquals("12,000원", food.rows[1].cells[0]?.text)
        assertEquals(null, food.rows[1].cells[2])
        assertEquals("삼계탕", food.rows[2].cells[3]?.text)
        // 합계는 모든 회차(12k+15k+20k), 점수 평균은 세 회차
        assertEquals(listOf("합계" to "47,000원", "평균" to "4.3", null, null), food.sums)
        // 줄이 하나면 아래 줄 없음
        assertEquals(listOf<Pair<String, String>?>(null), sheets[1].sums)
        // 합계/평균 고르기(2026-11-17)
        val groups = RecordPath.children(g, g.byId.getValue("p"))
        assertEquals(
            listOf("합계" to "47,000원", "합계" to "13", null, null),
            RecordTable.sheets(groups, agg = RecordTable.Agg.Sum).first().sums,
        )
        assertEquals(
            listOf("평균" to "15,667원", "평균" to "4.3", null, null),
            RecordTable.sheets(groups, agg = RecordTable.Agg.Average).first().sums,
        )
        // 항목마다 고르기: 가격만 평균, 점수는 기본(평균) 그대로
        assertEquals(
            listOf("평균" to "15,667원", "평균" to "4.3", null, null),
            RecordTable.sheets(groups, aggs = mapOf(RecordTable.aggKey("맛집", "가격") to RecordTable.Agg.Average)).first().sums,
        )
        assertEquals(
            listOf("합계" to "47,000원", "합계" to "13", null, null),
            RecordTable.sheets(groups, aggs = mapOf(RecordTable.aggKey("맛집", "점수") to RecordTable.Agg.Sum)).first().sums,
        )
    }

    @Test
    fun editCellsInPlace() {
        val g = ConnectionGraph(
            listOf(
                GraphBlock("p", "지역", "종로"),
                b("bin", "맛집", "빈대떡", 1, GraphWire.field("가격", "money", 12000), GraphWire.field("메뉴", "items", listOf("빈대떡", "막걸리")), GraphWire.field("재방문", "check", true)),
                b("sam", "맛집", "삼계탕", 2, GraphWire.field("가격", "money", 20000.5)),
            ),
        )
        val sheet = RecordTable.sheets(RecordPath.children(g, g.byId.getValue("p"))).first()
        val (price, menu, again) = sheet.columns
        val bin = sheet.rows.first { it.group.latest.title == "빈대떡" }
        val sam = sheet.rows.first { it.group.latest.title == "삼계탕" }
        assertEquals("12000", RecordTable.editText(bin, price))
        assertEquals("20000.5", RecordTable.editText(sam, price))
        assertEquals("빈대떡, 막걸리", RecordTable.editText(bin, menu))
        assertEquals("", RecordTable.editText(sam, menu))
        assertEquals(false, RecordTable.toggledCheck(bin, again)["value"])
        assertEquals(true, RecordTable.toggledCheck(sam, again)["value"])
        val b0 = bin.group.latest
        // 바꾸기: 자리 그대로
        val changed = RecordTable.withCell(b0, price, RecordTable.newField(sheet, price, "15000"))
        assertEquals(listOf("가격", "메뉴", "재방문"), changed.map { it["key"] })
        assertEquals(15000.0, changed[0]["value"])
        // 비우기: 그 칸만 빠짐
        assertEquals(listOf("메뉴", "재방문"), RecordTable.withCell(b0, price, null).map { it["key"] })
        // 없던 칸: 맨 뒤에
        assertEquals(listOf("가격", "메뉴"), RecordTable.withCell(sam.group.latest, menu, RecordTable.newField(sheet, menu, "죽")).map { it["key"] })
    }

    @Test
    fun newColumnsShowAtOnceAndGuessKind() {
        val g = ConnectionGraph(
            listOf(
                GraphBlock("p", "지역", "종로"),
                b("bin", "맛집", "빈대떡", 1, GraphWire.field("가격", "money", 12000)),
            ),
        )
        val sheet = RecordTable.withNewColumns(RecordTable.sheets(RecordPath.children(g, g.byId.getValue("p"))).first(), listOf("메모", "가격", " ", "인원"))
        assertEquals(listOf("가격", "메모", "인원"), sheet.columns.map { it.key })
        assertEquals(3, sheet.rows[0].cells.size)
        assertEquals(3, sheet.sums.size)
        val memo = sheet.columns[1]
        assertEquals(true, RecordTable.writable(memo))
        assertEquals("text", GraphWire.kindOf(RecordTable.newField(sheet, memo, "창가 자리")!!))
        assertEquals(4.0, RecordTable.newField(sheet, sheet.columns[2], "4")?.get("value"))
        assertEquals("number", GraphWire.kindOf(RecordTable.newField(sheet, sheet.columns[2], "4")!!))
        assertEquals(listOf("가격", "메모"), RecordTable.withCell(sheet.rows[0].group.latest, memo, RecordTable.newField(sheet, memo, "창가")).map { it["key"] })
    }

    @Test
    fun hideRowAndColumnWhileDrafting() {
        val g = ConnectionGraph(
            listOf(
                GraphBlock("p", "지역", "종로"),
                b("bin", "맛집", "빈대떡", 1, GraphWire.field("가격", "money", 12000), GraphWire.field("메모", "text", "줄 김")),
                b("sam", "맛집", "삼계탕", 2, GraphWire.field("가격", "money", 20000)),
            ),
        )
        val sheet = RecordTable.sheets(RecordPath.children(g, g.byId.getValue("p"))).first()
        val h = RecordTable.hide(sheet, "sam", "메모")
        assertEquals(listOf("빈대떡"), h.rows.map { it.group.latest.title })
        assertEquals(listOf("가격"), h.columns.map { it.key })
        assertEquals(1, h.rows[0].cells.size)
        assertEquals(1, h.sums.size)
        assertEquals(sheet, RecordTable.hide(sheet, null, null))
        assertEquals(sheet.columns, RecordTable.hide(sheet, null, "없음").columns)
    }

    @Test
    fun backlinksAndRenameKey() {
        val gb = GraphBlock("gb", "명소", "경복궁")
        val g = ConnectionGraph(
            listOf(
                GraphBlock("p", "지역", "종로"),
                b("bin", "맛집", "빈대떡", 1, GraphWire.field("가격", "money", 12000)),
                b("sam", "맛집", "삼계탕", 2),
            ),
        )
        val groups = RecordPath.children(g, g.byId.getValue("p"))
        val sheet = RecordTable.sheets(groups, backlinks = { grp -> if (grp.latest.id == "bin") listOf("근처 맛집" to gb, "근처 맛집" to gb) else emptyList() }).first()
        assertEquals(listOf("가격", "↙ 근처 맛집"), sheet.columns.map { it.key })
        assertEquals(RecordTable.BACK_KIND, sheet.columns[1].kind)
        assertEquals(false, RecordTable.writable(sheet.columns[1]))
        val bin = sheet.rows.first { it.group.latest.id == "bin" }
        assertEquals("경복궁", bin.cells[1]?.text)
        assertEquals(listOf("gb"), bin.cells[1]?.links)
        assertEquals(null, sheet.rows.first { it.group.latest.id == "sam" }.cells[1])
        assertEquals(2, sheet.sums.size)
        // 항목 이름 바꾸기: 자리·값 그대로
        val renamed = RecordTable.renameKey(bin.group.latest, sheet.columns[0], "값")
        assertEquals(listOf("값"), renamed.map { it["key"] })
        assertEquals(12000, renamed[0]["value"])
        assertEquals(bin.group.latest.wire, RecordTable.renameKey(bin.group.latest, sheet.columns[0], " "))
    }

    @Test
    fun editLinks() {
        val shop = GraphBlock("shop", "가게", "광장시장")
        val cafe = GraphBlock("cafe", "카페", "커피")
        val g = ConnectionGraph(
            listOf(
                GraphBlock("p", "지역", "종로"), shop, cafe,
                b("bin", "맛집", "빈대떡", 1, GraphWire.field("가게", "block", listOf(GraphWire.ref(shop), mapOf("label" to "토속촌")))),
            ),
        )
        val sheet = RecordTable.sheets(RecordPath.children(g, g.byId.getValue("p"))).first { it.keyword == "맛집" }
        val row = sheet.rows.first()
        val col = sheet.columns.first()
        assertEquals(listOf("shop") to listOf("토속촌"), RecordTable.linksOf(row, col))
        val f = RecordTable.linkField("가게", listOf(shop, cafe), listOf("토속촌"))!!
        assertEquals(3, GraphWire.refsOf(f["value"]).size)
        assertEquals("cafe", GraphWire.refsOf(RecordTable.linkField("가게", listOf(cafe))!!["value"]).single()["blockId"])
        assertEquals(null, RecordTable.linkField("가게", emptyList()))
        assertEquals("↙ ", RecordTable.BACK_MARK)
    }

    @Test
    fun newColumnsWithChosenKind() {
        val g = ConnectionGraph(listOf(GraphBlock("p", "지역", "종로"), b("bin", "맛집", "빈대떡", 1, GraphWire.field("가격", "money", 12000))))
        val base = RecordTable.sheets(RecordPath.children(g, g.byId.getValue("p"))).first()
        val sheet = RecordTable.withNewColumnsOf(base, listOf(RecordTable.Column("팁", "money"), RecordTable.Column("재방문", "check"), RecordTable.Column("가격", "text")))
        assertEquals(listOf("가격", "팁", "재방문"), sheet.columns.map { it.key })
        assertEquals(2000.0, RecordTable.newField(sheet, sheet.columns[1], "2,000")?.get("value"))
        assertEquals("money", GraphWire.kindOf(RecordTable.newField(sheet, sheet.columns[1], "2000")!!))
        assertEquals(true, RecordTable.newField(sheet, sheet.columns[2], "네")?.get("value"))
        assertEquals("number", RecordTable.guessKind("1,200"))
        assertEquals("text", RecordTable.guessKind("창가"))
        assertEquals("url", RecordTable.guessKind("https://instagram.com/p/x"))
        assertEquals("url", RecordTable.guessKind("http://example.com"))
        assertEquals(true, "check" in RecordTable.NEW_KINDS && "place" !in RecordTable.NEW_KINDS)
    }

    @Test
    fun retypeColumn() {
        val b0 = GraphBlock("bin", "맛집", "빈대떡", wire = listOf(GraphWire.field("가격", "text", "12,000"), GraphWire.field("메모", "text", "맛있음")))
        val price = RecordTable.Column("가격", "text")
        val memo = RecordTable.Column("메모", "text")
        val money = RecordTable.retype(b0, price, "값", "money")!!
        assertEquals("값", money[0]["key"])
        assertEquals("money", GraphWire.kindOf(money[0]))
        assertEquals(12000.0, money[0]["value"])
        // 읽지 못하면 칸은 남기고 값은 비움(2026-11-18).
        val cleared = RecordTable.retype(b0, memo, "평", "number")!!
        assertEquals("평", cleared[1]["key"])
        assertEquals("number", GraphWire.kindOf(cleared[1]))
        assertEquals(null, cleared[1]["value"])
        // 바뀐 게 없으면 null
        assertEquals(null, RecordTable.retype(b0, memo, "메모", "text"))
        assertEquals(null, RecordTable.retype(b0, RecordTable.Column("없음", "text"), "x", "text"))
        // 체크로
        val ck = RecordTable.retype(GraphBlock("x", "a", "b", wire = listOf(GraphWire.field("다녀옴", "text", "네"))), RecordTable.Column("다녀옴", "text"), "다녀옴", "check")!!
        assertEquals(true, ck[0]["value"])
        // 리스트 → 다중 선택: 열 값을 옵션으로
        val a = GraphBlock("a", "맛집", "A", wire = listOf(GraphWire.field("동행", "items", listOf("친구", "가족"))))
        val b = GraphBlock("b", "맛집", "B", wire = listOf(GraphWire.field("동행", "items", listOf("혼자"))))
        val col = RecordTable.Column("동행", "items")
        val like = RecordTable.choiceLikeOf(listOf(a, b), col, "동행", "choices")!!
        assertEquals(listOf("친구", "가족", "혼자"), GraphWire.optionsOf(like))
        val wire = RecordTable.retype(a, col, "동행", "choices", like)!!
        assertEquals("choices", GraphWire.kindOf(wire[0]))
        assertEquals(listOf("친구", "가족"), wire[0]["value"])
        assertEquals(listOf("친구", "가족", "혼자"), GraphWire.optionsOf(wire[0]))
        assertTrue("choices" in RecordTable.NEW_KINDS)
    }

    @Test
    fun withWireRereadsLinks() {
        val shop = GraphBlock("shop", "가게", "광장시장")
        val b0 = GraphBlock("bin", "맛집", "빈대떡", parentId = "p")
        val nb = GraphWire.withWire(b0, listOf(GraphWire.field("가격", "money", 1000), GraphWire.linkField("가게", listOf(shop))))
        assertEquals(listOf("shop"), nb.links.single().targetIds)
        assertEquals("p", nb.parentId)
        assertEquals(2, nb.wire.size)
    }

    @Test
    fun linkColumnsShowLinkedTitles() {
        val shop = GraphBlock("shop", "가게", "광장시장")
        val g = ConnectionGraph(
            listOf(
                GraphBlock("p", "지역", "종로"),
                shop,
                b("bin", "맛집", "빈대떡", 1, GraphWire.linkField("가게", listOf(shop))),
                b("sam", "맛집", "삼계탕", 2, GraphWire.linkField("가게", emptyList(), "토속촌")),
            ),
        )
        val sheet = RecordTable.sheets(RecordPath.children(g, g.byId.getValue("p"))).first { it.keyword == "맛집" }
        assertEquals(listOf("가게"), sheet.columns.map { it.key })
        val byTitle = sheet.rows.associateBy { it.group.latest.title }
        assertEquals("광장시장", byTitle.getValue("빈대떡").cells[0]?.text)
        assertEquals(listOf("shop"), byTitle.getValue("빈대떡").cells[0]?.links)
        assertEquals("토속촌", byTitle.getValue("삼계탕").cells[0]?.text)
        assertEquals(emptyList<String>(), byTitle.getValue("삼계탕").cells[0]?.links)
        assertEquals(false, RecordTable.writable(sheet.columns[0]))
    }

    @Test
    fun addRowTextBecomesFieldLikeTheColumn() {
        val g = ConnectionGraph(
            listOf(
                GraphBlock("p", "지역", "종로"),
                b("bin", "맛집", "빈대떡", 1, GraphWire.field("가격", "money", 12000), GraphWire.field("메뉴", "items", listOf("빈대떡")), GraphWire.field("재방문", "check", true)),
            ),
        )
        val sheet = RecordTable.sheets(RecordPath.children(g, g.byId.getValue("p"))).first()
        val (price, menu, again) = sheet.columns
        assertEquals(15000.0, RecordTable.newField(sheet, price, "15,000")?.get("value"))
        assertEquals("money", GraphWire.kindOf(RecordTable.newField(sheet, price, "15,000")!!))
        assertEquals(null, RecordTable.newField(sheet, price, "비쌈"))
        assertEquals(listOf("국수", "만두"), RecordTable.newField(sheet, menu, "국수, 만두")?.get("value"))
        assertEquals(null, RecordTable.newField(sheet, menu, "  "))
        assertEquals(false, RecordTable.writable(again))
    }

    @Test
    fun selfSheetComesFirstWithOwnFields() {
        val g = ConnectionGraph(
            listOf(
                GraphBlock("p", "지역", "종로", wire = listOf(GraphWire.field("메모", "text", "골목"))),
                b("bin", "맛집", "빈대떡", 1, GraphWire.field("가격", "money", 12000)),
            ),
        )
        val self = RecordPath.groupOf(g, g.byId.getValue("p"))
        val sheets = RecordTable.sheets(RecordPath.children(g, g.byId.getValue("p")), self)
        assertEquals(true, sheets.first().self)
        assertEquals("지역", sheets.first().keyword)
        assertEquals(listOf("메모"), sheets.first().columns.map { it.key })
        assertEquals("골목", sheets.first().rows[0].cells[0]?.text)
        assertEquals(listOf("맛집"), sheets.drop(1).map { it.keyword })
    }

    @Test
    fun hideColumns_dropsCellsAndSums() {
        val cols = listOf(RecordTable.Column("가격", "money"), RecordTable.Column("메모", "text"), RecordTable.Column("점수", "score"))
        val g = RecordPath.Group(listOf(GraphWire.block("k", mapOf("keyword" to "맛집", "title" to "k"), 1L, 1L)), 1L)
        val sheet = RecordTable.Sheet(
            "맛집", cols,
            listOf(RecordTable.Row(g, listOf(RecordTable.Cell("1원"), RecordTable.Cell("a"), RecordTable.Cell("3")))),
            listOf("합계" to "1원", null, "평균" to "3"),
        )
        val h = RecordTable.hideColumns(sheet, setOf("메모", "없음"))
        org.junit.Assert.assertEquals(listOf("가격", "점수"), h.columns.map { it.key })
        org.junit.Assert.assertEquals(listOf("1원", "3"), h.rows[0].cells.map { it?.text })
        org.junit.Assert.assertEquals(listOf("합계" to "1원", "평균" to "3"), h.sums)
        org.junit.Assert.assertSame(sheet, RecordTable.hideColumns(sheet, emptySet()))
    }

    @Test
    fun orderColumns_andMoveKey() {
        val cols = listOf(RecordTable.Column("a", "text"), RecordTable.Column("b", "text"), RecordTable.Column("c", "number"))
        val g = RecordPath.Group(listOf(GraphWire.block("k", mapOf("keyword" to "맛집", "title" to "k"), 1L, 1L)), 1L)
        val sheet = RecordTable.Sheet("맛집", cols, listOf(RecordTable.Row(g, listOf(RecordTable.Cell("1"), RecordTable.Cell("2"), RecordTable.Cell("3")))), listOf(null, null, "합계" to "3"))
        val o = RecordTable.orderColumns(sheet, listOf("c", "없음", "a"))
        org.junit.Assert.assertEquals(listOf("c", "a", "b"), o.columns.map { it.key })
        org.junit.Assert.assertEquals(listOf("3", "1", "2"), o.rows[0].cells.map { it?.text })
        org.junit.Assert.assertEquals("합계" to "3", o.sums[0])
        org.junit.Assert.assertEquals(listOf("b", "a", "c"), RecordTable.moveKey(listOf("a", "b", "c"), "b", -1))
        org.junit.Assert.assertEquals(listOf("a", "b", "c"), RecordTable.moveKey(listOf("a", "b", "c"), "c", 1))
    }

    @Test
    fun choiceFilter_passesAndCounts() {
        fun b(id: String, v: Any?) = GraphWire.block(id, mapOf("keyword" to "맛집", "title" to id, "fields" to listOf(GraphWire.field("테마", "choices", v))), 1L, 1L)
        val a = b("a", listOf("궁궐", "시장"))
        val c = b("c", listOf("시장"))
        val n = GraphWire.block("n", mapOf("keyword" to "맛집", "title" to "n"), 1L, 1L)
        val f = RecordTable.ChoiceFilter("테마", setOf("궁궐"))
        org.junit.Assert.assertTrue(RecordTable.passes(a, f))
        org.junit.Assert.assertFalse(RecordTable.passes(c, f))
        org.junit.Assert.assertFalse(RecordTable.passes(n, f))
        org.junit.Assert.assertTrue(RecordTable.passes(n, null))
        val sheet = RecordTable.Sheet("맛집", listOf(RecordTable.Column("테마", "choices")),
            listOf(a, c).map { RecordTable.Row(RecordPath.Group(listOf(it), 1L), listOf(null)) }, listOf(null))
        org.junit.Assert.assertEquals(listOf("시장" to 2, "궁궐" to 1), RecordTable.choiceCounts(sheet)["테마"])
    }

    @Test
    fun listFilter_itemsAreChips() {
        fun b(id: String, v: Any?) = GraphWire.block(id, mapOf("keyword" to "책", "title" to id, "fields" to listOf(GraphWire.field("장르", "items", v))), 1L, 1L)
        val a = b("a", listOf("소설", " 고전 ", "소설"))
        val c = b("c", listOf("에세이"))
        org.junit.Assert.assertEquals(listOf("소설", "고전"), RecordTable.filterValues(a.wire.first()))
        val f = RecordTable.ChoiceFilter("장르", setOf("고전"))
        org.junit.Assert.assertTrue(RecordTable.passes(a, f))
        org.junit.Assert.assertFalse(RecordTable.passes(c, f))
        val sheet = RecordTable.Sheet("책", listOf(RecordTable.Column("장르", "items")),
            listOf(a, c).map { RecordTable.Row(RecordPath.Group(listOf(it), 1L), listOf(null)) }, listOf(null))
        org.junit.Assert.assertEquals(listOf("고전" to 1, "소설" to 1, "에세이" to 1), RecordTable.choiceCounts(sheet)["장르"])
    }

    @Test
    fun sortRows_textNumberDate_blanksLast() {
        fun b(t: String, price: Double?, day: String?) = GraphWire.block(t, mapOf("keyword" to "맛집", "title" to t, "fields" to listOfNotNull(
            price?.let { GraphWire.moneyField("가격", "KRW", it) }, day?.let { GraphWire.field("날", "date", it) })), 1L, 1L)
        val rows = listOf(b("다", 3000.0, "2025/04/05"), b("가", null, "2025/04/03~2025/04/04"), b("나", 1000.0, null))
            .map { RecordTable.Row(RecordPath.Group(listOf(it), 1L), listOf(null, null)) }
        val sheet = RecordTable.Sheet("맛집", listOf(RecordTable.Column("가격", "money"), RecordTable.Column("날", "date")), rows, listOf(null, null))
        fun titles(s: RecordTable.Sort) = RecordTable.sortRows(sheet, s).rows.map { it.group.latest.title }
        org.junit.Assert.assertEquals(listOf("가", "나", "다"), titles(RecordTable.Sort(RecordTable.TITLE_SORT, false)))
        org.junit.Assert.assertEquals(listOf("다", "나", "가"), titles(RecordTable.Sort(RecordTable.TITLE_SORT, true)))
        org.junit.Assert.assertEquals(listOf("나", "다", "가"), titles(RecordTable.Sort("가격", false)))
        org.junit.Assert.assertEquals(listOf("다", "나", "가"), titles(RecordTable.Sort("가격", true)))
        org.junit.Assert.assertEquals(listOf("가", "다", "나"), titles(RecordTable.Sort("날", false)))
        org.junit.Assert.assertEquals(listOf("다", "가", "나"), titles(RecordTable.Sort("날", true)))
    }
}
