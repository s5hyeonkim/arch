package com.arch.sns.feature.feed

import com.arch.sns.core.data.PostRead
import com.arch.sns.core.domain.model.Moderation
import com.arch.sns.core.domain.model.PostId
import com.arch.sns.core.domain.model.PostView
import com.arch.sns.core.domain.model.UserId
import com.arch.sns.core.domain.model.Visibility
import com.arch.sns.core.domain.model.Post as DomainPost
import com.arch.sns.core.model.User
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class FeedRankingTest {
    private val author = User("u1", "a", "A", "")

    @Test
    fun dropsPrivateAndOldPosts() {
        val now = Instant.parse("2026-10-29T12:00:00Z")
        val reads = listOf(
            read("new-public", now.minusSeconds(3600), Visibility.Public, likes = 1),
            read("private", now.minusSeconds(3600), Visibility.Private, likes = 99),
            read("old", now.minusSeconds(20L * 24 * 3600), Visibility.Public, likes = 99),
        )
        val ranked = rankFeed(reads, now)
        assertEquals(listOf("new-public"), ranked.map { it.view.post.id.value })
    }

    @Test
    fun prefersHigherReactionScore() {
        val now = Instant.parse("2026-10-29T12:00:00Z")
        val reads = listOf(
            read("quiet", now.minusSeconds(100), Visibility.Public, likes = 0),
            read("hot", now.minusSeconds(200), Visibility.Public, likes = 10),
        )
        assertEquals(listOf("hot", "quiet"), rankFeed(reads, now).map { it.view.post.id.value })
    }

    @Test
    fun followedStoriesKeepNewestPostPerPerson() {
        val now = Instant.parse("2026-10-29T12:00:00Z")
        val mina = User("mina", "mina", "미나", "")
        val jun = User("jun", "jun", "준", "")
        val other = User("other", "other", "다른", "")
        val reads = listOf(
            read("jun-old", now.minusSeconds(8_000), Visibility.Public, likes = 0, author = jun),
            read("jun-new", now.minusSeconds(1_000), Visibility.Public, likes = 0, author = jun),
            read("jun-private", now.minusSeconds(10), Visibility.Private, likes = 0, author = jun),
            read("mina", now.minusSeconds(3_000), Visibility.Public, likes = 0, author = mina),
            read("other", now.minusSeconds(20), Visibility.Public, likes = 0, author = other),
        )
        val stories = followedStories(reads, setOf("mina", "jun"), now)
        assertEquals(listOf("jun", "mina"), stories.map { it.user.id })
        assertEquals("jun-new", stories.first().postId)
    }

    @Test
    fun myProfileStaysAtTheLeftOfFollowedStories() {
        val me = User("me", "sohyeon", "소현", "")
        val mina = User("mina", "mina", "미나", "")
        val stories = listOf(FollowedStory(mina, "mina-post"))
        val pinned = pinMe(me, stories)
        assertEquals(listOf("me", "mina"), pinned.map { it.user.id })
    }

    private fun read(
        id: String,
        at: Instant,
        visibility: Visibility,
        likes: Int,
        author: User = this.author,
    ) = PostRead(
        view = PostView(
            post = DomainPost(
                id = PostId(id),
                authorId = UserId(author.id),
                title = "",
                body = id,
                frames = emptyList(),
                visibility = visibility,
                moderation = Moderation.Normal,
                publishedAt = at,
                updatedAt = at,
            ),
            likeCount = likes,
        ),
        author = author,
        blocks = emptyList(),
    )
}
