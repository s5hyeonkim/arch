package com.arch.sns.core.data

import com.arch.sns.core.domain.model.BlockId
import com.arch.sns.core.domain.model.Frame
import com.arch.sns.core.domain.model.Moderation
import com.arch.sns.core.model.NoteBlock
import com.arch.sns.core.model.User
import com.arch.sns.core.model.Visibility
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PostViewMappingTest {
    private val now = Instant.parse("2026-01-01T00:00:00Z")
    private val me = User("me", "me", "나", "")

    @Test
    fun `StoredPost to domain Post keeps frames and visibility`() {
        val stored = StoredPost(
            id = "p1",
            authorId = "me",
            body = "본문",
            createdAt = now,
            title = "제목",
            visibility = Visibility.Private,
            frames = listOf(Frame.Photo("a.jpg", "캡션"), Frame.BlockRef(BlockId("b1"))),
        )
        val domain = stored.toDomainPost()
        assertEquals("p1", domain.id.value)
        assertEquals("me", domain.authorId.value)
        assertEquals("제목", domain.title)
        assertEquals("본문", domain.body)
        assertEquals(2, domain.frames.size)
        assertEquals(com.arch.sns.core.domain.model.Visibility.Private, domain.visibility)
        assertEquals(Moderation.Normal, domain.moderation)
    }

    @Test
    fun `toPostView puts reactions on PostView not on domain Post`() {
        val block = NoteBlock(id = "b", keyword = "방문", title = "집", fields = emptyList(), ownerId = "me")
        val stored = StoredPost(
            id = "p1",
            authorId = "me",
            body = "",
            createdAt = now,
            title = "글",
            rank = 3,
            frames = listOf(Frame.BlockRef(BlockId("b"))),
        )
        val snap = SocialSnapshot(
            currentUserId = "me",
            users = mapOf(me.id to me),
            posts = listOf(stored),
            comments = listOf(StoredComment("c", "p1", "me", "댓글", now)),
            likes = setOf("me" to "p1"),
            bookmarks = setOf("me" to "p1"),
            follows = emptySet(),
            blocks = mapOf("b" to block.toDomainBlock()),
        )
        val view = snap.toPostView(stored)!!
        assertEquals(1, view.likeCount)
        assertTrue(view.likedByMe)
        assertTrue(view.bookmarkedByMe)
        assertEquals(1, view.bookmarkCount)
        assertEquals(1, view.commentCount)
        assertEquals(3, view.rank)
        assertEquals("p1", view.post.id.value)
        assertFalse(view.underReview)

        val model = view.toModelPost(author = me, blocks = snap.blocksForPost(stored), tags = listOf("방문"))
        assertEquals("me", model.author.id)
        assertEquals(1, model.likeCount)
        assertTrue(model.likedByMe)
        assertEquals(listOf("방문"), model.tags)
        assertEquals("b", model.frames.single().blockId)
        assertEquals("방문", model.blocks.single().keyword)

        val read = snap.toPostRead(stored)!!
        assertEquals(view.post.id, read.view.post.id)
        assertEquals(me.id, read.author.id)
        assertEquals("방문", read.blocks.single().keyword)
        assertEquals(model.id, read.asModelPost().id)
    }
}
