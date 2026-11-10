package com.arch.sns.core.data

import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.domain.model.FieldValue
import com.arch.sns.core.domain.model.Moderation
import com.arch.sns.core.model.FieldForm
import com.arch.sns.core.model.FieldKind
import com.arch.sns.core.model.FilledField
import com.arch.sns.core.model.NoteBlock
import com.arch.sns.core.model.Visibility
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockModelBridgeTest {
    @Test
    fun `NoteBlock to domain Block and back keeps id keyword title owner`() {
        val note = NoteBlock(
            id = "b1",
            keyword = "독서",
            title = "데미안",
            ownerId = "me",
            fields = listOf(FilledField(FieldForm("저자", FieldKind.Text), "헤르만 헤세")),
            visibility = Visibility.Private,
            underReview = true,
        )
        val domain = note.toDomainBlock(originPostId = "p1", version = 3, updatedAt = Instant.EPOCH)
        assertEquals("b1", domain.id.value)
        assertEquals("me", domain.ownerId.value)
        assertEquals("독서", domain.keyword)
        assertEquals("데미안", domain.title)
        assertEquals(Moderation.Review, domain.moderation)
        assertEquals("p1", domain.originPostId?.value)
        assertEquals(3, domain.version)
        assertEquals(1, domain.fields.size)
        assertEquals(FieldType.Text, domain.fields.single().type)
        assertEquals(FieldValue.Text("헤르만 헤세"), domain.fields.single().value)

        val back = domain.toNoteBlock(archiveNo = 2)
        assertEquals(note.id, back.id)
        assertEquals(note.keyword, back.keyword)
        assertEquals(note.title, back.title)
        assertEquals(note.ownerId, back.ownerId)
        assertEquals(Visibility.Private, back.visibility)
        assertTrue(back.underReview)
        assertEquals(2, back.archiveNo)
        assertEquals("저자", back.fields.single().form.key)
        assertEquals("헤르만 헤세", back.fields.single().value)
    }

    @Test
    fun `ensureBlockIndex lifts embedded blocks with ownerId`() {
        val post = StoredPost(
            id = "p",
            authorId = "alice",
            body = "",
            createdAt = Instant.EPOCH,
            blocks = listOf(NoteBlock(id = "b", keyword = "방문", title = "집", fields = emptyList())),
        )
        val snap = SocialSnapshot(
            currentUserId = "alice",
            users = emptyMap(),
            posts = listOf(post),
            comments = emptyList(),
            likes = emptySet(),
            follows = emptySet(),
        ).ensureBlockIndex()
        assertEquals("alice", snap.blocks["b"]?.ownerId)
        assertEquals("방문", snap.blockOrNull("b")?.keyword)
        assertEquals(1, snap.allBlocks().size)
    }

    @Test
    fun `blocksForPost prefers snapshot map over embedded copy`() {
        val embedded = NoteBlock(id = "b", keyword = "방문", title = "옛 제목", fields = emptyList(), ownerId = "alice")
        val post = StoredPost(
            id = "p",
            authorId = "alice",
            body = "",
            createdAt = Instant.EPOCH,
            blocks = listOf(embedded),
            frames = listOf(com.arch.sns.core.model.NoteFrame(id = "f", blockId = "b")),
        )
        val snap = SocialSnapshot(
            currentUserId = "alice",
            users = emptyMap(),
            posts = listOf(post),
            comments = emptyList(),
            likes = emptySet(),
            follows = emptySet(),
            blocks = mapOf("b" to embedded.copy(title = "새 제목")),
        )
        assertEquals("새 제목", snap.blocksForPost(post).single().title)
        assertEquals(
            listOf("b1", "b2"),
            assemblePostBlocks(
                frameBlockIds = listOf("b1", "b2", "b1"),
                byId = mapOf("b1" to NoteBlock(id = "b1", keyword = "a", title = "1", fields = emptyList())),
                fallback = mapOf("b2" to NoteBlock(id = "b2", keyword = "b", title = "2", fields = emptyList())),
            ).map { it.id },
        )
    }
}
