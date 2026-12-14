package com.arch.sns.core.domain.graph

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordTournamentTest {
    @Test
    fun leavesAreRecordsWithNoChildrenInScope() {
        val seoul = GraphBlock("seoul", "국내여행", "서울")
        val day = GraphBlock("day", "일정", "1일차", parentId = "seoul")
        val cafe = GraphBlock("cafe", "카페", "대림", parentId = "day", photos = listOf("p"))
        val outside = GraphBlock("out", "카페", "밖")
        val g = ConnectionGraph(listOf(seoul, day, cafe, outside))
        assertEquals(listOf("cafe"), RecordTournament.leaves(g, seoul).map { it.id })
        assertEquals(setOf("cafe", "out"), RecordTournament.leaves(g, null).map { it.id }.toSet())
    }

    @Test
    fun otherEpisodesLeavesAreIncluded() {
        val parent = GraphBlock("p", "여행", "서울")
        val ep1 = GraphBlock("e1", "일정", "하루", parentId = "p", createdAt = 1)
        val ep2 = GraphBlock("e2", "일정", "하루", parentId = "p", createdAt = 2)
        val leaf = GraphBlock("leaf", "맛집", "빈대떡", parentId = "e2")
        val g = ConnectionGraph(listOf(parent, ep1, ep2, leaf))
        assertEquals(setOf("e1", "leaf"), RecordTournament.leaves(g, ep1).map { it.id }.toSet())
    }

    @Test
    fun bracketTakesTheLargestFullField() {
        assertNull(RecordTournament.bracketSize(15))
        assertEquals(16, RecordTournament.bracketSize(16))
        assertEquals(16, RecordTournament.bracketSize(31))
        assertEquals(32, RecordTournament.bracketSize(32))
        assertEquals(32, RecordTournament.bracketSize(63))
        assertEquals(64, RecordTournament.bracketSize(64))
        assertEquals(64, RecordTournament.bracketSize(127))
        assertEquals(128, RecordTournament.bracketSize(128))
        assertEquals(128, RecordTournament.bracketSize(200))
    }

    @Test
    fun bracketSizesListsEveryFieldThatFitsFromSixteen() {
        assertEquals(emptyList<Int>(), RecordTournament.bracketSizes(15))
        assertEquals(listOf(16), RecordTournament.bracketSizes(16))
        assertEquals(listOf(16), RecordTournament.bracketSizes(31))
        assertEquals(listOf(32, 16), RecordTournament.bracketSizes(32))
        assertEquals(listOf(32, 16), RecordTournament.bracketSizes(40))
        assertEquals(listOf(64, 32, 16), RecordTournament.bracketSizes(64))
        assertEquals(listOf(128, 64, 32, 16), RecordTournament.bracketSizes(200))
    }

    @Test
    fun drawPicksExactCountFromLeaves() {
        val leaves = (0 until 40).map { GraphBlock("id$it", "맛집", "가게$it") }
        val drawn = RecordTournament.draw(leaves, random = Random(1))!!
        assertEquals(32, drawn.size)
        assertEquals(drawn.map { it.id }.toSet().size, 32)
        assertTrue(drawn.all { it.id.removePrefix("id").toInt() in 0 until 40 })
        assertEquals(drawn.map { it.id }, RecordTournament.draw(leaves, random = Random(1))!!.map { it.id })
        assertNull(RecordTournament.draw(leaves.take(15), random = Random(1)))
        val sixteen = RecordTournament.draw(leaves, size = 16, random = Random(2))!!
        assertEquals(16, sixteen.size)
        assertNull(RecordTournament.draw(leaves, size = 64, random = Random(1)))
    }

    @Test
    fun choicesLeadWithAllThenKeywordsByCount() {
        val cards = listOf(
            RecordTournament.Card("1", "a", "카페"),
            RecordTournament.Card("2", "b", "맛집"),
            RecordTournament.Card("3", "c", "맛집"),
        )
        val choices = RecordTournament.choices(cards)
        assertEquals(null, choices[0].keyword)
        assertEquals(3, choices[0].count)
        assertEquals("맛집", choices[1].keyword)
        assertEquals(2, choices[1].count)
        assertEquals("카페", choices[2].keyword)
        assertNull(RecordTournament.drawCards(cards, random = Random(1)))
    }

    @Test
    fun winnersAdvanceUntilOneRemains() {
        val cards = listOf("A", "B", "C", "D").map { RecordTournament.Card(it, it, "맛집") }
        var board: RecordTournament.Board = RecordTournament.start(cards)
        val quarters = (board as RecordTournament.Board.Live).round
        assertEquals("4강", quarters.name)
        assertEquals(2, quarters.matches.size)
        board = RecordTournament.pick(board, cards[0])
        assertEquals(1, (board as RecordTournament.Board.Live).round.index)
        board = RecordTournament.pick(board, cards[3])
        val final = (board as RecordTournament.Board.Live).round
        assertEquals("결승", final.name)
        assertEquals(listOf("A", "D"), listOf(final.match.left.id, final.match.right.id))
        board = RecordTournament.pick(board, cards[0])
        val won = board as RecordTournament.Board.Over
        assertEquals("A", won.champion.id)
        assertEquals("A", (RecordTournament.pick(board, cards[3]) as RecordTournament.Board.Over).champion.id)
    }
}
