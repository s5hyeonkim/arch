package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionGraphTest {

    private fun b(
        id: String,
        kw: String,
        title: String = id,
        parent: String? = null,
        links: List<String> = emptyList(),
        fields: List<GraphField> = emptyList(),
        created: Long = 0L,
        updated: Long = 0L,
    ) = GraphBlock(
        id = id, keyword = kw, title = title, parentId = parent, parentKey = parent?.let { "상위" },
        links = if (links.isEmpty()) emptyList() else listOf(GraphLink("페어링", links)),
        fields = fields, createdAt = created, updatedAt = updated,
    )

    private val laphroaig = listOf(
        b("d", "증류소", "라프로익"),
        b("w", "위스키", "라프로익 10", parent = "d"),
        b("t1", "시음", "라프로익 10", parent = "w", created = 1, fields = listOf(GraphField("노즈", "피트, 바다"))),
        b("t2", "시음", "라프로익10", parent = "w", created = 2, fields = listOf(GraphField("노즈", "복숭아"))),
        b("p", "구매", "라프로익 10", parent = "w"),
        b("v", "요리", "봉골레", links = listOf("t1")),
        b("e1", "전시", "모네"),
        b("e2", "전시", "후기 인상파", links = listOf("e1")),
        b("x", "시음", "글렌피딕 12"),
    )

    @Test
    fun galaxiesAreParentTreesAndLinksDoNotMerge() {
        // 2026-11-11: 묶음은 상위·하위 나무만. 링크(봉골레 → 시음, 후기 인상파 → 모네)는 묶음을 합치지 않는다.
        val g = ConnectionGraph(laphroaig)
        assertEquals(2, g.galaxies.size)
        // 2026-11-15: 같은 기록(t1, t2)은 최근 것(t2) 하나로 접힌다.
        assertEquals(setOf("d", "w", "t2", "p"), g.galaxies[0].blocks.map { it.id }.toSet())
        assertTrue(g.galaxies[1].isField)
        assertEquals(setOf("v", "e1", "e2", "x"), g.galaxies[1].blocks.map { it.id }.toSet())
        assertTrue(g.sameGalaxy("t1", "d"))
        assertTrue(!g.sameGalaxy("v", "t1"))
        assertTrue(!g.sameGalaxy("e1", "e2")) // 들판끼리는 같은 묶음이 아니다
    }

    @Test
    fun cloudsAreKeywordsInsideAGalaxy() {
        val g = ConnectionGraph(laphroaig)
        val clouds = g.galaxies[0].clouds
        assertEquals("구매", clouds.first().keyword) // 블록 수가 같으면 이름순(같은 기록은 하나로 세서 시음도 1)
        // 최상위 부모(증류소)는 구름이 아니라 은하 핵(2026-11-10).
        assertEquals("증류소", g.galaxies[0].core?.keyword)
        assertEquals(setOf("위스키", "시음", "구매"), clouds.map { it.keyword }.toSet())
        assertEquals(g.galaxies[0].size, g.galaxies[0].blocks.size)
    }

    @Test
    fun bohrShellsFillTwoEightEighteen() {
        val (shells, overflow) = Bohr.fill((1..30).toList())
        assertEquals(listOf(2, 8, 18, 2), shells.map { it.size })
        assertTrue(overflow.isEmpty())
        val (_, rest) = Bohr.fill((1..285).toList())
        assertEquals(5, rest.size)
        assertEquals(280, Bohr.total)
    }

    @Test
    fun innerShellHoldsTheMostLinkedBlock() {
        val many = listOf(b("hub", "시음")) + (1..12).map { b("n$it", "시음", links = if (it <= 3) listOf("hub") else emptyList(), updated = it.toLong()) } +
            listOf(b("o", "요리", links = listOf("hub")))
        val g = ConnectionGraph(many)
        // 상위가 없으면 링크만으로는 묶음이 되지 않아 모두 들판(2026-11-11). 들판의 구름도 링크 많은 블록이 안쪽.
        assertTrue(g.galaxies.single().isField)
        val cloud = g.galaxies[0].clouds.first { it.keyword == "시음" }
        assertEquals("hub", cloud.shells[0].first().id)
        assertTrue(cloud.shells[0].all { it.id in setOf("hub", "n1", "n2", "n3") }) // 첫 껍질(2칸)은 링크가 있는 블록부터
    }

    @Test
    fun sameRecordsMatchKeywordAndTitleIgnoringSpaces() {
        val g = ConnectionGraph(laphroaig)
        assertEquals(listOf("t1", "t2"), g.sameRecords(g.byId.getValue("t2")).map { it.id })
        assertTrue(g.sameRecords(g.byId.getValue("p")).isEmpty()) // 키워드가 다르면 다른 기록
        assertTrue(g.sameRecords(g.byId.getValue("x")).isEmpty()) // 하나뿐
    }

    @Test
    fun ancestorsAndDescendants() {
        val g = ConnectionGraph(laphroaig)
        assertEquals(listOf("w", "d"), g.ancestors(g.byId.getValue("t1")).map { it.id })
        assertEquals(4, g.descendantCount(g.byId.getValue("d")))
        assertEquals(3, g.descendantCount(g.byId.getValue("w")))
    }

    @Test
    fun linkCountAndLinkedFrom() {
        val g = ConnectionGraph(laphroaig)
        val t1 = g.byId.getValue("t1")
        assertEquals(2, g.linkCount(t1)) // 상위 1 + 나를 링크한 봉골레 1
        assertEquals(listOf("v"), g.linkedFrom["t1"]!!.map { it.first.id })
    }

    @Test
    fun cycleDoesNotHang() {
        val g = ConnectionGraph(listOf(b("a", "k", parent = "b"), b("b", "k", parent = "a")))
        assertEquals(listOf("b"), g.ancestors(g.byId.getValue("a")).map { it.id })
        assertEquals(1, g.descendantCount(g.byId.getValue("a")))
    }


    @Test
    fun layoutIsStableAndRotates() {
        val g = ConnectionGraph(laphroaig)
        val a = GraphLayout(g)
        val b2 = GraphLayout(ConnectionGraph(laphroaig))
        assertEquals(a.position("t1", 0f), b2.position("t1", 0f))
        assertTrue(a.position("t1", 0f) != a.position("t1", 10f))
        assertEquals(a.position("t2", 3f), a.position("t1", 3f)) // 접힌 기록은 대표 자리
        assertEquals(a.blocks.keys, laphroaig.map { it.id }.toSet() - "t1")
        // 은하는 서로 겹치지 않는다
        val gs = a.galaxies
        for (i in gs.indices) for (j in i + 1 until gs.size) {
            val d = kotlin.math.hypot(gs[i].x - gs[j].x, gs[i].y - gs[j].y)
            assertTrue(d >= gs[i].radius + gs[j].radius)
        }
    }

    @Test
    fun emptyGraph() {
        val g = ConnectionGraph(emptyList())
        assertTrue(g.galaxies.isEmpty())
        val l = GraphLayout(g)
        assertEquals(4, l.bounds().size)
    }

    @Test
    fun keywordTitlesListsTitlesOfThatKeyword() {
        val g = ConnectionGraph(listOf(
            GraphBlock(id = "a", keyword = "수유", title = "분유", createdAt = 1),
            GraphBlock(id = "b", keyword = "수유", title = "분유", createdAt = 3),
            GraphBlock(id = "c", keyword = "수유", title = "모유", createdAt = 2),
            GraphBlock(id = "d", keyword = "수면", title = "낮잠", createdAt = 4),
        ))
        val r = g.keywordTitles(" 수 유 ")
        assertEquals(listOf("수유"), r.map { it.first })
        assertEquals(listOf("분유" to 2, "모유" to 1), r[0].second.map { it.title to it.count })
        assertEquals("b", r[0].second[0].latestId)
        assertEquals(listOf("수면", "수유"), g.keywordTitles("@수").map { it.first })
        assertEquals(emptyList<Any>(), g.keywordTitles("수"))
        assertEquals(emptyList<Any>(), g.keywordTitles("@"))
    }

    @Test
    fun sameRecordsNeedSameParentAndFoldIntoLatest() {
        // 2026-11-15: 같은 기록은 분류 + 타이틀 + 상위. 상위가 다르면 다른 기록, 같은 기록은 우주 보기에서 최근 것 하나로.
        val g = ConnectionGraph(
            listOf(
                b("s25", "여행", "2025 서울"),
                b("b26", "여행", "2026 부산"),
                b("m1", "맛집", "빈대떡", parent = "s25", created = 1),
                b("m2", "맛집", "빈 대떡", parent = "s25", created = 3),
                b("m3", "맛집", "빈대떡", parent = "b26", created = 2),
                b("c1", "메모", "줄", parent = "m1", created = 4),
            ),
        )
        assertEquals(listOf("m1", "m2"), g.sameRecords(g.byId.getValue("m1")).map { it.id })
        assertTrue(g.sameRecords(g.byId.getValue("m3")).isEmpty())
        assertEquals("m2", g.repOf("m1"))
        assertTrue(g.isFolded(g.byId.getValue("m1")))
        assertEquals(2, g.recordCount(g.byId.getValue("m2")))
        val drawn = g.galaxies.flatMap { it.blocks }.map { it.id }
        assertTrue("m1" !in drawn && "m2" in drawn && "m3" in drawn)
        assertEquals(g.galaxyOf["m2"], g.galaxyOf["m1"])
        assertEquals("m2", g.sameRecordOf("맛집", "빈대떡", "s25")?.id)
        assertEquals("m3", g.sameRecordOf("맛집", "빈대떡", "b26")?.id)
        assertEquals(null, g.sameRecordOf("맛집", "빈대떡", null))
        val titles = g.keywordTitles("맛집").single().second
        assertEquals(listOf("2025 서울" to 2, "2026 부산" to 1), titles.map { it.parentTitle to it.count })
        // 같은 이름이 다른 상위에도 있으면 고를 때 경로로 가른다(2026-11-16).
        assertEquals("2025 서울 > 빈 대떡", g.pickLabel(g.byId.getValue("m2")))
        assertEquals("2026 부산 > 빈대떡", g.pickLabel(g.byId.getValue("m3")))
        assertEquals("줄", g.pickLabel(g.byId.getValue("c1")))
    }



    @Test
    fun orbitLayoutPutsChildrenAroundTheirParent() {
        // 2026-11-16: 핵이 있는 은하는 상위 둘레를 하위가 돈다. 손자(2단계)까지 고리, 3단계부터 손자 곁 먼지.
        val g = ConnectionGraph(
            listOf(
                b("s", "국내여행", "서울"),
                b("j", "지역", "종로", parent = "s"),
                b("m1", "맛집", "빈대떡", parent = "j", created = 1),
                b("m2", "맛집", "빈대떡", parent = "j", created = 2),
                b("x", "메뉴", "녹두", parent = "m1"),
                b("y", "메모", "줄", parent = "x"),
            ),
        )
        val l = GraphLayout(g)
        assertEquals(true, l.blocks.getValue("s").core)
        assertEquals("s", l.blocks.getValue("j").parent)
        assertEquals("j", l.blocks.getValue("m2").parent)
        assertEquals(2, l.blocks.getValue("m2").depth)
        // 3단계부터 먼지: 접힌 m1의 하위 x와 그 아래 y 모두 대표 m2 곁
        assertTrue(l.blocks.getValue("x").dust && l.blocks.getValue("y").dust)
        assertEquals("m2", l.blocks.getValue("x").parent)
        assertEquals("m2", l.blocks.getValue("y").parent)
        // 하위는 상위에서 고리 반지름만큼 떨어져 있다
        val (sx, sy) = l.position("j", 7f)!!
        val (mx, my) = l.position("m2", 7f)!!
        assertTrue(kotlin.math.abs(l.blocks.getValue("m2").orbit - kotlin.math.hypot(mx - sx, my - sy)) < 0.01f)
        assertTrue(l.rings.any { it.center == "s" } && l.rings.any { it.center == "j" })
        assertEquals(GraphLayout(ConnectionGraph(g.blocks)).position("x", 3f), l.position("x", 3f))
    }
}
