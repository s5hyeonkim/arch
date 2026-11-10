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

        val withArchive = domain.copy(archiveNo = 2)
        val back = withArchive.toNoteBlock()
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
        assertEquals("alice", snap.blocks["b"]?.ownerId?.value)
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
            frames = listOf(com.arch.sns.core.domain.model.Frame.BlockRef(com.arch.sns.core.domain.model.BlockId("b"))),
        )
        val snap = SocialSnapshot(
            currentUserId = "alice",
            users = emptyMap(),
            posts = listOf(post),
            comments = emptyList(),
            likes = emptySet(),
            follows = emptySet(),
            blocks = mapOf("b" to embedded.copy(title = "새 제목").toDomainBlock()),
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

    @Test
    fun `withoutEmbeddedBlocks keeps map and frames as source of truth`() {
        val block = NoteBlock(id = "b", keyword = "방문", title = "집", fields = emptyList(), ownerId = "alice")
        val post = StoredPost(
            id = "p",
            authorId = "alice",
            body = "",
            createdAt = Instant.EPOCH,
            frames = listOf(com.arch.sns.core.domain.model.Frame.BlockRef(com.arch.sns.core.domain.model.BlockId("b"))),
        )
        val snap = SocialSnapshot(
            currentUserId = "alice",
            users = emptyMap(),
            posts = listOf(post),
            comments = emptyList(),
            likes = emptySet(),
            follows = emptySet(),
            blocks = mapOf("b" to block.toDomainBlock()),
        ).withoutEmbeddedBlocks()
        assertTrue(snap.posts.single().blocks.isEmpty())
        assertEquals("집", snap.blocksForPost(snap.posts.single()).single().title)
        assertTrue(snap.posts.single().refersToBlock("b"))
        val note = snap.posts.single().frames.toNoteFrames().single()
        assertEquals("b", note.blockId)
    }

    @Test
    fun `NoteFrame round-trips to domain Frame`() {
        val photo = com.arch.sns.core.model.NoteFrame(id = "p", photoKey = "x.jpg", caption = "캡션")
        val domain = photo.toDomainFrame() as com.arch.sns.core.domain.model.Frame.Photo
        assertEquals("x.jpg", domain.storagePath)
        assertEquals("캡션", domain.caption)
        assertEquals("x.jpg", domain.toNoteFrame(0).photoKey)
        assertEquals("캡션", domain.toNoteFrame(0).caption)
    }

    @Test
    fun `ensureLinkIndex lifts frames and postsLinking prefers links`() {
        val block = NoteBlock(id = "b", keyword = "방문", title = "집", fields = emptyList(), ownerId = "alice")
        val post = StoredPost(
            id = "p",
            authorId = "alice",
            body = "",
            createdAt = Instant.EPOCH,
            frames = listOf(com.arch.sns.core.domain.model.Frame.BlockRef(com.arch.sns.core.domain.model.BlockId("b"))),
        )
        val snap = SocialSnapshot(
            currentUserId = "alice",
            users = emptyMap(),
            posts = listOf(post),
            comments = emptyList(),
            likes = emptySet(),
            follows = emptySet(),
            blocks = mapOf("b" to block.toDomainBlock()),
        ).ensureLinkIndex()
        assertEquals(1, snap.links.size)
        val link = snap.links.single()
        assertEquals("p", link.postId.value)
        assertEquals("b", link.blockId.value)
        assertTrue(link.publishedHere)
        assertEquals(listOf("p"), snap.postsLinking("b").map { it.id })
    }

    @Test
    fun `blockFromWire and PostBlockRef project to NoteBlock`() {
        val domain = blockFromWire(
            blockId = "b1",
            keyword = "방문",
            title = "집",
            ownerId = "alice",
            visibility = "private",
            moderation = "review",
            archiveNo = 7,
        )
        assertEquals("b1", domain.id.value)
        assertEquals(com.arch.sns.core.domain.model.Visibility.Private, domain.visibility)
        assertEquals(Moderation.Review, domain.moderation)
        assertEquals(7, domain.archiveNo)

        val note = PostBlockRef(block = domain, unavailable = true, originOwnerId = "bob")
            .toNoteBlock(ownerHandle = "alice_h", originHandle = "bob_h")
        assertEquals("방문", note.keyword)
        assertTrue(note.unavailable)
        assertEquals("alice", note.ownerId)
        assertEquals("bob", note.originOwnerId)
        assertEquals("alice_h", note.ownerHandle)
        assertEquals("bob_h", note.originHandle)
        assertEquals(7, note.archiveNo)
        assertTrue(note.underReview)
    }
}
