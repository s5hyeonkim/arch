package com.arch.sns.core.data

import com.arch.sns.core.domain.model.BlockId
import com.arch.sns.core.domain.model.Frame
import com.arch.sns.core.model.NoteBlock
import com.arch.sns.core.model.User
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockUserTest {
    @Test
    fun blockHidesPostsProfileCommentsAndFollows() = runBlocking {
        val now = Instant.parse("2026-01-01T00:00:00Z")
        val me = User("me", "me", "나", "")
        val other = User("other", "other", "남", "")
        val block = NoteBlock(id = "b", keyword = "방문", fields = emptyList(), title = "집", ownerId = "other")
        val theirPost = StoredPost(
            id = "p-other",
            authorId = "other",
            body = "남의 글",
            createdAt = now,
            frames = listOf(Frame.BlockRef(BlockId("b"))),
        )
        val myPost = StoredPost(
            id = "p-me",
            authorId = "me",
            body = "내 글",
            createdAt = now.plusSeconds(60),
            frames = listOf(Frame.BlockRef(BlockId("b"))),
        )
        val store = InMemorySocialStore(
            SocialSnapshot(
                currentUserId = "me",
                users = mapOf(me.id to me, other.id to other),
                posts = listOf(theirPost, myPost),
                comments = listOf(StoredComment("c", "p-me", "other", "댓글", now)),
                likes = emptySet(),
                follows = setOf("me" to "other", "other" to "me"),
                blocks = mapOf("b" to block.toDomainBlock()),
            ),
        )
        val repo = SocialRepositoryImpl(store)

        repo.block("other")

        assertTrue(repo.observeFeedRead().first().none { it.author.id == "other" })
        assertNull(repo.observeProfileRead("other").first())
        assertNull(repo.observePostRead("p-other").first())
        val mine = repo.observePostRead("p-me").first()
        assertEquals(true, mine?.blocks?.single()?.unavailable)
        assertTrue(repo.observeComments("p-me").first().isEmpty())
        assertEquals(0, mine?.view?.commentCount)
        assertTrue(store.current().follows.isEmpty())
        assertEquals(listOf("other"), repo.observeBlocked().first().map { it.id })

        val likesBefore = store.current().likes.size
        repo.toggleLike("p-other")
        repo.toggleFollow("other")
        assertEquals(likesBefore, store.current().likes.size)
        assertTrue(store.current().follows.isEmpty())

        repo.unblock("other")
        assertTrue(repo.observeFeedRead().first().any { it.author.id == "other" })
        assertEquals("방문", repo.observePostRead("p-me").first()?.blocks?.single()?.keyword)
        assertEquals(1, repo.observeComments("p-me").first().size)
    }

    @Test
    fun someoneElseStillSeesTheLinkedBlockAndComment() = runBlocking {
        val now = Instant.parse("2026-01-01T00:00:00Z")
        val block = NoteBlock(id = "b", keyword = "방문", fields = emptyList(), title = "집", ownerId = "other")
        val store = InMemorySocialStore(
            SocialSnapshot(
                currentUserId = "third",
                users = mapOf(
                    "me" to User("me", "me", "나", ""),
                    "other" to User("other", "other", "남", ""),
                    "third" to User("third", "third", "셋", ""),
                ),
                posts = listOf(
                    StoredPost(
                        id = "p-other",
                        authorId = "other",
                        body = "",
                        createdAt = now,
                        frames = listOf(Frame.BlockRef(BlockId("b"))),
                    ),
                    StoredPost(
                        id = "p-me",
                        authorId = "me",
                        body = "내 글",
                        createdAt = now.plusSeconds(60),
                        frames = listOf(Frame.BlockRef(BlockId("b"))),
                    ),
                ),
                comments = listOf(StoredComment("c", "p-me", "other", "댓글", now)),
                likes = emptySet(),
                follows = emptySet(),
                blockings = setOf("me" to "other"),
                blocks = mapOf("b" to block.toDomainBlock()),
            ),
        )
        val repo = SocialRepositoryImpl(store)
        val mine = repo.observePostRead("p-me").first()
        assertEquals("방문", mine?.blocks?.single()?.keyword)
        assertEquals(false, mine?.blocks?.single()?.unavailable)
        assertEquals(1, repo.observeComments("p-me").first().size)
        assertEquals("other", repo.observePostRead("p-other").first()?.author?.id)
    }
}
