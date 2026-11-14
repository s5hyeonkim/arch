package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Test

class ShareFeedTest {
    private val now = 100L * 86_400_000L
    private val h = 3_600_000L
    private val trip = ShareInfo("r", "owner", "여름휴가", mapOf("owner" to "owner", "me" to "editor", "kim" to "editor"))
    private val ended = ShareInfo("e", "owner", "끝난 것", mapOf("me" to "editor"), ended = true)
    private fun b(id: String, who: String, at: Long, share: String = "r", title: String = id) =
        GraphBlock(id = id, keyword = "맛집", title = title, createdAt = at, ownerId = who, shareId = share)

    @Test
    fun groupsRunsByPersonAndShare() {
        val blocks = listOf(
            b("a", "kim", now - 5 * h), b("b", "kim", now - 4 * h - 1), b("c", "kim", now - 4 * h + 10 * 60_000),
            b("d", "kim", now - h), // 3시간 띄움 → 새 카드
            b("e", "owner", now - 2 * h),
            b("m", "me", now - h), // 내 기록은 빼고
            b("o", "kim", now - 20 * 86_400_000L), // 14일 지난 것도 빼고
            b("x", "kim", now - h, share = "e"), // 끝난 공유도 빼고
        )
        val cards = ShareFeed.cards(listOf(trip, ended), blocks, me = "me", now = now)
        assertEquals(listOf(listOf("d"), listOf("e"), listOf("c", "b", "a")), cards.map { it.blockIds })
        assertEquals("@kim님이 3개 기록했어요", ShareFeed.headline(cards[2], "kim"))
        assertEquals("@kim님이 기록했어요", ShareFeed.headline(cards[0], "kim"))
        assertEquals("c · b · a", ShareFeed.summary(cards[2]))
        assertEquals(emptyList<ShareFeedCard>(), ShareFeed.cards(listOf(trip), blocks, "me", now, muted = setOf("r")))
    }

    @Test
    fun summaryShowsRest() {
        val many = (1..5).map { b("t$it", "kim", now - it * 60_000L, title = "맛집 $it") }
        val card = ShareFeed.cards(listOf(trip), many, "me", now).single()
        assertEquals("맛집 1 · 맛집 2 · 맛집 3 외 2개", ShareFeed.summary(card))
    }
}
