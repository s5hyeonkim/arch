package com.arch.sns.core.domain.graph

import kotlin.random.Random

/**
 * 토너먼트(2026-12-04).
 * 지금 길 아래(없으면 전체)에서 하위가 없는 기록만 모아, 16·32·64·128 중 **채울 수 있는 강**을 고른다(최소 16강, 12-10: 가장 큰 강만 강제하지 않음).
 * 고른 수만큼 무작위로 뽑아 둘씩 붙이고 이긴 쪽이 올라간다. 뽑히지 않은 잎은 그 판에 나오지 않고, 결과는 기록에 쓰지 않는다.
 */
object RecordTournament {
    private val fields = intArrayOf(128, 64, 32, 16)

    data class Card(
        val id: String,
        val title: String,
        val keyword: String,
        val photo: String? = null,
    )

    data class Match(val left: Card, val right: Card)

    data class Round(
        /** `16강`, `8강`, `4강`, `결승`. */
        val name: String,
        val matches: List<Match>,
        /** 지금 보여주는 대전. */
        val index: Int = 0,
        /** 이 강에서 이미 이긴 기록. 다음 강은 이 순서대로 붙는다. */
        val advanced: List<Card> = emptyList(),
    ) {
        val match: Match get() = matches[index]
    }

    /** 진행 중이거나, 한 명이 남은 끝. */
    sealed interface Board {
        val field: Int

        data class Live(override val field: Int, val round: Round) : Board
        data class Over(override val field: Int, val champion: Card) : Board
    }

    /** 잎이 채울 수 있는 강(큰 것부터). 16 미만이면 빈 목록. */
    fun bracketSizes(leafCount: Int): List<Int> = fields.filter { leafCount >= it }

    /** 채울 수 있는 가장 큰 강. 못 채우면 null. */
    fun bracketSize(leafCount: Int): Int? = bracketSizes(leafCount).firstOrNull()

    /** 시작 고르기 한 줄. [keyword]가 null이면 전체. */
    data class Choice(val keyword: String?, val count: Int)

    /** [within] 아래 잎. null이면 전체. 하위가 있는 기록은 빠진다. 같은 기록의 다른 회차 아래도 포함한다. */
    fun leaves(graph: ConnectionGraph, within: GraphBlock?): List<GraphBlock> {
        val pool = if (within == null) graph.blocks else RecordPath.subtree(graph, within, allInstances = true)
        return pool.filter { graph.children[it.id].isNullOrEmpty() }
    }

    fun cards(leaves: List<GraphBlock>): List<Card> = leaves.map { it.toCard() }

    /** 첫 줄은 전체. 그 다음은 분류, 많은 쪽부터. */
    fun choices(cards: List<Card>): List<Choice> {
        val byKeyword = cards.groupBy { it.keyword }
            .map { (keyword, rows) -> Choice(keyword, rows.size) }
            .sortedWith(compareByDescending<Choice> { it.count }.thenBy { it.keyword.orEmpty() })
        return listOf(Choice(null, cards.size)) + byKeyword
    }

    /** [leaves]에서 [size]장(없으면 가장 큰 강) 뽑아 카드로. 16개 미만이면 null. */
    fun draw(leaves: List<GraphBlock>, size: Int? = null, random: Random = Random): List<Card>? =
        drawCards(cards(leaves), size, random)

    /** [cards]에서 [size]장(없으면 가장 큰 강) 뽑는다. 16개 미만·불가능한 강이면 null. */
    fun drawCards(cards: List<Card>, size: Int? = null, random: Random = Random): List<Card>? {
        val n = size ?: bracketSize(cards.size) ?: return null
        if (n !in fields || cards.size < n) return null
        return cards.shuffled(random).take(n)
    }

    /** [cards]는 2의 거듭제곱(16·32·64·128). 앞에서부터 둘씩 붙인다. */
    fun start(cards: List<Card>): Board.Live {
        require(cards.size >= 2 && cards.size and (cards.size - 1) == 0) { "tournament size ${cards.size}" }
        return Board.Live(cards.size, roundOf(cards))
    }

    /** 지금 대전의 한쪽을 고른다. 그 강이 끝나면 이긴 기록끼리 다음 강. 둘만 남으면 우승. */
    fun pick(board: Board, winner: Card): Board {
        val live = board as? Board.Live ?: return board
        val match = live.round.match
        if (winner.id != match.left.id && winner.id != match.right.id) return board
        val advanced = live.round.advanced + winner
        if (live.round.index + 1 < live.round.matches.size) {
            return live.copy(round = live.round.copy(index = live.round.index + 1, advanced = advanced))
        }
        if (advanced.size == 1) return Board.Over(live.field, advanced.first())
        return live.copy(round = roundOf(advanced))
    }

    private fun roundOf(players: List<Card>): Round = Round(
        name = if (players.size == 2) "결승" else "${players.size}강",
        matches = players.chunked(2).map { Match(it[0], it[1]) },
    )

    private fun GraphBlock.toCard() = Card(id, title, keyword, cover)
}
