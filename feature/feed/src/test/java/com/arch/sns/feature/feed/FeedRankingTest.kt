package com.arch.sns.feature.feed

import com.arch.sns.core.model.Post
import com.arch.sns.core.model.User
import com.arch.sns.core.model.Visibility
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class FeedRankingTest {
    private val author = User("u1", "a", "A", "")

    @Test
    fun dropsPrivateAndOldPosts() {
        val now = Instant.parse("2026-10-29T12:00:00Z")
        val posts = listOf(
            post("new-public", now.minusSeconds(3600), Visibility.Public, likes = 1),
            post("private", now.minusSeconds(3600), Visibility.Private, likes = 99),
            post("old", now.minusSeconds(20L * 24 * 3600), Visibility.Public, likes = 99),
        )
        val ranked = rankFeed(posts, now)
        assertEquals(listOf("new-public"), ranked.map { it.id })
    }

    @Test
    fun prefersHigherReactionScore() {
        val now = Instant.parse("2026-10-29T12:00:00Z")
        val posts = listOf(
            post("quiet", now.minusSeconds(100), Visibility.Public, likes = 0),
            post("hot", now.minusSeconds(200), Visibility.Public, likes = 10),
        )
        assertEquals(listOf("hot", "quiet"), rankFeed(posts, now).map { it.id })
    }

    @Test
    fun followedStoriesKeepNewestPostPerPerson() {
        val now = Instant.parse("2026-10-29T12:00:00Z")
        val mina = User("mina", "mina", "미나", "")
        val jun = User("jun", "jun", "준", "")
        val other = User("other", "other", "다른", "")
        val posts = listOf(
            post("jun-old", now.minusSeconds(8_000), Visibility.Public, likes = 0, author = jun),
            post("jun-new", now.minusSeconds(1_000), Visibility.Public, likes = 0, author = jun),
            post("jun-private", now.minusSeconds(10), Visibility.Private, likes = 0, author = jun),
            post("mina", now.minusSeconds(3_000), Visibility.Public, likes = 0, author = mina),
            post("other", now.minusSeconds(20), Visibility.Public, likes = 0, author = other),
        )
        val stories = followedStories(posts, setOf("mina", "jun"), now)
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

    private fun post(
        id: String,
        at: Instant,
        visibility: Visibility,
        likes: Int,
        author: User = this.author,
    ) = Post(
        id = id,
        author = author,
        body = id,
        createdAt = at,
        likeCount = likes,
        likedByMe = false,
        commentCount = 0,
        visibility = visibility,
    )
}
