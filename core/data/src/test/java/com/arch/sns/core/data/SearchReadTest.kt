package com.arch.sns.core.data

import com.arch.sns.core.domain.model.BlockId
import com.arch.sns.core.domain.model.Frame
import com.arch.sns.core.model.FilledField
import com.arch.sns.core.model.FieldForm
import com.arch.sns.core.model.FieldKind
import com.arch.sns.core.model.NoteBlock
import com.arch.sns.core.model.User
import com.arch.sns.core.model.Visibility
import com.arch.sns.core.model.parseQuery
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchReadTest {
    private val now = Instant.parse("2026-10-29T12:00:00Z")
    private val me = User("me", "me", "나", "")

    @Test
    fun searchPostReadsMatchesKeywordWithoutAsModelPost() {
        val block = NoteBlock(
            id = "b",
            keyword = "시음",
            title = "글렌",
            fields = listOf(FilledField(FieldForm("바틀명", FieldKind.Text), "테오도라")),
            ownerId = "me",
        )
        val stored = StoredPost(
            id = "p1",
            authorId = "me",
            body = "미네랄",
            createdAt = now,
            title = "여름",
            visibility = Visibility.Public,
            frames = listOf(Frame.Photo("a.jpg"), Frame.BlockRef(BlockId("b"))),
        )
        val snap = SocialSnapshot(
            currentUserId = "me",
            users = mapOf(me.id to me),
            posts = listOf(stored),
            comments = emptyList(),
            likes = emptySet(),
            bookmarks = emptySet(),
            follows = emptySet(),
            blocks = mapOf("b" to block.toDomainBlock()),
        )
        val read = snap.toPostRead(stored)!!
        val hits = searchPostReads(listOf(read), parseQuery("@시음"))
        assertEquals(1, hits.single().frameIndex)
        assertEquals("p1", hits.single().read.view.post.id.value)

        assertEquals(1, searchPostReads(listOf(read), parseQuery("테오도라")).size)
        assertTrue(searchPostReads(listOf(read), parseQuery("@방문")).isEmpty())
    }
}
